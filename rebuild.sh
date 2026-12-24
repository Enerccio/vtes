#!/bin/bash

# Updates VTES on a Docker server from its Git checkout: pulls the branch the checkout is on, builds the image and restarts the
# container. The app keeps running while the new version is built, so a failed build leaves the old one up. The Update button of the
# home page runs it through the update watcher (tools/update-watcher). See docs/deploy.md.
#
# Usage: ./rebuild.sh [--force] [--build-only] [--stop-first]
# --force       builds and restarts even when there are no new commits.
# --build-only  pulls and builds, and leaves the running version alone; the next run starts the new one.
# --stop-first  stops the container before the build, for a server without the memory for the app and the build together. The app is
#               down for the whole build.
FORCE=0
BUILD_ONLY=0
STOP_FIRST=0
for ARG in "$@"; do
    case "$ARG" in
        --force) FORCE=1 ;;
        --build-only) BUILD_ONLY=1 ;;
        --stop-first) STOP_FIRST=1 ;;
        *)
            echo "Usage: $0 [--force] [--build-only] [--stop-first]"
            exit 1
            ;;
    esac
done

cd "$(dirname "$0")" || exit 1

fail() {
    echo "$1"
    exit 1
}

if [ "$BUILD_ONLY" = "1" ] && [ "$STOP_FIRST" = "1" ]; then
    fail "--build-only leaves the running version alone, --stop-first stops it: give one of them"
fi

# Run as root (sudo, a system service) in a checkout of another user: git refuses a repository of another owner, and what it wrote
# into .git would belong to root. So git runs as the owner of the checkout.
if [ "$(id -u)" = "0" ] && command -v runuser >/dev/null 2>&1; then
    OWNER=$(stat -c %U . 2>/dev/null)
    if [ -n "$OWNER" ] && [ "$OWNER" != "root" ] && [ "$OWNER" != "UNKNOWN" ]; then
        OWNER_HOME=$(getent passwd "$OWNER" | cut -d: -f6)
        git() { runuser -u "$OWNER" -- env HOME="$OWNER_HOME" git "$@"; }
    fi
fi

git fetch || fail "Git fetch failed"
LOCAL=$(git rev-parse HEAD) || fail "Not a Git checkout"
REMOTE=$(git rev-parse '@{u}') || fail "The branch has no upstream to update from"

# The commit the running container was built from, written at the end of a successful run. It differs from the checkout after a build
# that failed (or was not started): the next run then builds again although there is nothing new to pull.
DEPLOYED_FILE=".rebuild-deployed"
DEPLOYED=$(cat "$DEPLOYED_FILE" 2>/dev/null)
if [ -z "$DEPLOYED" ]; then
    # never run here: a container there is was made from this checkout with docker compose
    DEPLOYED="none"
    [ -n "$(docker compose ps -q vtes 2>/dev/null)" ] && DEPLOYED="$LOCAL"
fi
write_deployed() {
    echo "$1" > "$DEPLOYED_FILE"
    # written as root: the owner of the checkout runs the script too
    [ -n "${OWNER_HOME:-}" ] && chown "$OWNER" "$DEPLOYED_FILE"
    return 0
}

if [ "$LOCAL" = "$REMOTE" ] && [ "$DEPLOYED" = "$LOCAL" ] && [ "$FORCE" = "0" ] && [ "$BUILD_ONLY" = "0" ]; then
    echo "Nothing new in the Git repository, VTES keeps running."
    exit 0
fi

if [ "$FORCE" = "1" ]; then
    echo "Forced rebuild."
elif [ "$LOCAL" = "$REMOTE" ]; then
    echo "No new commits: building the checkout as it is."
else
    echo "New commits found."
fi

if [ "$STOP_FIRST" = "1" ]; then
    docker compose down
fi

# what runs now, so that the next run builds again when this one ends early
write_deployed "$DEPLOYED"

# The pull may change this script; bash would go on reading the old one, so a changed script starts again
OLD_SCRIPT=$(git rev-parse HEAD:rebuild.sh)
git pull --ff-only || fail "Git pull failed, the old version keeps running"
if [ "$(git rev-parse HEAD:rebuild.sh)" != "$OLD_SCRIPT" ]; then
    echo "rebuild.sh changed, starting it again"
    exec bash ./rebuild.sh "$@"
fi
# the platform is a submodule: the commit the pull brought
if ! git submodule sync -q || ! git submodule update --init; then
    fail "Git submodule update failed, the old version keeps running"
fi

COMMIT=$(git rev-parse HEAD)
echo "Building VTES $(git rev-parse --short HEAD) with llm-vaadin-commons $(git -C llm-vaadin-commons rev-parse --short HEAD)"
IMAGE=$(docker compose config --images | head -n 1)
IMAGE=${IMAGE%:latest}
[ -n "$IMAGE" ] || fail "docker-compose.yml could not be read"
# the image that runs gets a name of its own, or Docker may drop it when the new one takes its place
CONTAINER=$(docker compose ps -q vtes 2>/dev/null | head -n 1)
RUNNING=""
[ -n "$CONTAINER" ] && RUNNING=$(docker inspect -f '{{.Image}}' "$CONTAINER" 2>/dev/null)
[ -n "$RUNNING" ] && docker tag "$RUNNING" "$IMAGE:running"

docker compose build || fail "The build failed, the old version keeps running"

if [ "$BUILD_ONLY" = "1" ]; then
    echo "Built. ./rebuild.sh starts it."
    exit 0
fi

# the image that ran until now stays as <image>:previous, the one before it goes
if [ -n "$RUNNING" ]; then
    if [ "$RUNNING" != "$(docker image inspect -f '{{.Id}}' "$IMAGE")" ]; then
        BEFORE=$(docker image inspect -f '{{.Id}}' "$IMAGE:previous" 2>/dev/null)
        docker tag "$IMAGE:running" "$IMAGE:previous"
        [ -n "$BEFORE" ] && [ "$BEFORE" != "$RUNNING" ] && docker rmi "$BEFORE" >/dev/null 2>&1
    fi
    docker rmi "$IMAGE:running" >/dev/null
fi

# replaces the container (with --force also when the image came out the same), and waits for its health check
RECREATE=()
[ "$FORCE" = "1" ] && RECREATE=(--force-recreate)
docker compose up -d ${RECREATE[@]+"${RECREATE[@]}"} --wait --wait-timeout 300 || fail "The new version was started but does not answer: docker compose logs vtes"

write_deployed "$COMMIT"
echo "VTES $(git rev-parse --short HEAD) is running"
