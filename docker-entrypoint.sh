#!/bin/sh
# Runs as root only to make the data folder writable for the jetty user, then starts Jetty as jetty.
#
# The data folder is a bind mount: when Docker creates a missing one on a Linux host it is owned by root, and jetty couldn't write the
# database. The owner is changed only when the folder isn't jetty's yet, so a large data folder isn't walked at every start.
set -e

DATA_DIR="${VTES_DATA:-/var/vtes}"

# the jetty image's own entrypoint (prepares the start command), run after this one
if [ -x /docker-entrypoint.sh ]; then
    set -- /docker-entrypoint.sh "$@"
fi

if [ "$(id -u)" = "0" ]; then
    mkdir -p "$DATA_DIR"
    jetty_uid="$(id -u jetty)"
    if [ "$(stat -c %u "$DATA_DIR")" != "$jetty_uid" ]; then
        echo "Changing the owner of $DATA_DIR to jetty ($jetty_uid:$(id -g jetty))"
        chown -R jetty:jetty "$DATA_DIR"
    fi
    # setpriv keeps root's HOME: programs the app starts (Claude Code) keep their files there
    HOME="$(getent passwd jetty | cut -d: -f6)"
    export HOME
    exec setpriv --reuid=jetty --regid=jetty --init-groups "$@"
fi

# started as another user (docker run --user, user: in compose): the folder must be writable for it already
exec "$@"
