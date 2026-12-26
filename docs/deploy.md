# VTES on a server (Docker)

The app runs in a container made from a checkout of this repository: Jetty 12 on Java 25 with the app at `/`. `rebuild.sh` updates it, and an administrator
can start the same from the home page.

| File | What it is |
|---|---|
| `Dockerfile`, `.dockerignore` | build the image: the platform from the submodule `llm-vaadin-commons` at the commit this repository names, then the app. Only sources and the deck lists of `data/decks` go in: no card images, no frames or fonts of custom cards, nobody's data |
| `docker-compose.yml` | the container: port, data folder, memory, log |
| `.env` | this server's settings (below); not in Git |
| `claude.env` | the login of Claude Code; not in Git |
| `docker-entrypoint.sh` | makes the data folder belong to `jetty` (uid 999), then starts Jetty as that user |
| `rebuild.sh` | pulls, builds, restarts |
| `tools/update-watcher/` | runs `rebuild.sh` when an administrator asks for it on the home page |

## Install

Docker with Docker Compose 2.24 or newer, and Git. The container takes up to 3 GB of memory, the build about as much beside it.

```sh
git clone --recurse-submodules https://github.com/Enerccio/vtes.git
cd vtes
docker compose up -d --build        # the first build takes several minutes
```

The app is then at `http://127.0.0.1:8080`, from the server itself only. **The first visitor makes the administrator's account**, so do that before anyone else
can reach the page. Everyone else gets an account from an administrator (*Users* in the administration) and changes their password with the button of a person at the top of the page. The administration at the bottom of the home page then downloads the card images and the archive of winning decks, and copies the frames and
fonts of custom cards from a folder of the container (put them below the data folder, which is `/var/vtes` there).

### Settings: `.env`

One `NAME=value` a line, in the file `.env` beside `docker-compose.yml`; all are optional. `docker compose up -d` applies a change.

| Name | Default | What it is |
|---|---|---|
| `VTES_LISTEN` | `127.0.0.1:8080` | the address and port of the server the app is reached at |
| `VTES_DATA_DIR` | `./vtes-data` | the folder with everything the app keeps; an absolute path, or one that starts with `./` or `../` |
| `VTES_JAVA_OPTIONS` | `-Djava.awt.headless=true -Xms256m -Xmx1536m` | the options of Java; the app's settings can go here too (`-Dvtes.trial-threads=2`) |
| `VTES_CLAUDE_CODE` | `0` | `1` puts Claude Code into the image (below) |
| `VTES_NAME` | `vtes-app` | the name of the container and the image, for a second VTES on the same server |
| `TZ` | `UTC` | the time zone, `Europe/Prague` |

The pages about writing cards link to the manual at `https://enerccio.github.io/vtes`. `-Dvtes.manual=<address>` names another place for it, `-Dvtes.manual=` takes the links away; nothing
in the app needs it.

### HTTPS

The app speaks plain HTTP: put a reverse proxy with HTTPS before it. The proxy has to pass WebSockets on, not buffer the answers, let requests live long and be large (the import of custom cards takes files of up to 300 MB; nginx: `client_max_body_size 300m`), and send
`X-Forwarded-For` and `X-Forwarded-Proto`, from which the app knows the visitor's address and that it is reached by HTTPS. These headers are believed from
whoever sends them, so with a proxy leave the app on `127.0.0.1`.

### Claude Code

The players and assistants played by Claude (administrators only) need the program `claude` in the container. Set `VTES_CLAUDE_CODE=1`, make a token with `claude setup-token` on
any computer, and write it into `claude.env`:

```
CLAUDE_CODE_OAUTH_TOKEN=<the token>
```

`chmod 600 claude.env`, then `docker compose up -d --build`. The token reaches the container when it starts; it is not in the image. The version of Claude Code is that of the
day this part of the image was built: `docker compose build --no-cache` takes the newest. Models set up in the app (a server of your own) need none of this.

## Update

```sh
./rebuild.sh
```

It pulls the branch the checkout is on, brings the submodule to the commit that belongs to it, builds the image **while the old version keeps running**, then replaces the
container and waits until the new one answers. With nothing new it does nothing. When the pull or the build fails, the old version is still up and the next run
builds again.

| Option | What it does |
|---|---|
| `--force` | builds and restarts also when there is nothing new |
| `--build-only` | pulls and builds, and leaves the running version alone; the next run starts the new one |
| `--stop-first` | stops the app before the build, for a server without the memory for both; it is down for the whole build |

The image that ran before stays as `vtes-app:previous`. To go back to it: `docker tag vtes-app:previous vtes-app && docker compose up -d`. A version that changed the database
does not go back by that alone: the copy of the database from before the change has to be put back too (see [Backup](#backup)). Docker keeps what the builds can use again, some
gigabytes: `docker builder prune` frees them.

### From the home page

In its container the app reaches neither the checkout nor Docker. Asked for an update, it writes the file `update/request` into the data folder; the **update watcher** on the
server sees it, runs `rebuild.sh --force`, and writes what the page shows: the branch, its newest commit, how the last update ended (`update/status.properties`) and its output
(`update/update.log`). On Linux with systemd, once:

```sh
sudo tools/update-watcher/install.sh
```

This makes the units `vtes-update.service`, `.path` (a request) and `.timer` (every 15 minutes, a look at the remote). `--name NAME` gives them another name, `--user USER` runs them as
a user instead of root (one who may use Docker and write into `update` of the data folder), `--uninstall` removes them. Run it again after changing `VTES_DATA_DIR`. Without systemd run
`tools/update-watcher/watch.sh` from cron every minute. The watcher runs whatever the branch contains: follow only a repository you trust.

An administrator then has *Update* in the administration of the home page: the version that runs, whether there is a newer one, *Update and restart*, and the log. Only
administrators see it, and it is there only on a server where the watcher has run. The restart ends the games and tests that are being played; saved games stay.

## Backup

Everything the app keeps is in the data folder: the database `vtes.sqlite`, saved games, the pictures of custom cards, the models' notes, card images and the archive of
winning decks (these two can be downloaded again). Beside it, keep `.env` and `claude.env`.

- **The whole folder:** `docker compose stop`, copy the folder, `docker compose start`. The files of the database belong together only while the app is stopped.
- **The app's own copies:** before a new version changes the database, the app writes a copy to `db-backups/pre-migration-….sqlite`. It is in the same folder, so it is no backup
  of the server. To put one back: stop the app, move `vtes.sqlite` with its `-wal` and `-shm` away, copy the file to `vtes.sqlite`, and start the version it belongs to.

## Watching it

`docker ps` says `(healthy)` once the app has started and its database answers; the same is at `/health`, without a login, for a monitoring tool. The log:
`docker compose logs -f vtes`.
