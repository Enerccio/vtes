# Stages: builder (the platform from the submodule llm-vaadin-commons, then the WAR) and runtime (the image: Jetty 12 on Java 25
# with the WAR at /). How it is used: docs/deploy.md. The submodule must be checked out (git submodule update --init).

FROM maven:3.9-eclipse-temurin-25 AS builder

WORKDIR /build

# The POMs alone, and the libraries they need: this layer is made again only when a POM changes. What go-offline can't see (what a
# Maven plugin loads while it runs, Node.js and the npm packages of the frontend) is downloaded by the builds below.
COPY pom.xml ./
COPY .mvn ./.mvn
COPY llm-vaadin-commons/pom.xml ./llm-vaadin-commons/
COPY llm-vaadin-commons/protocol/pom.xml ./llm-vaadin-commons/protocol/
COPY vtes-cards/pom.xml ./vtes-cards/
COPY vtes-dsl/pom.xml ./vtes-dsl/
COPY vtes-scripts/pom.xml ./vtes-scripts/
COPY vtes-engine/pom.xml ./vtes-engine/
COPY vtes-bots/pom.xml ./vtes-bots/
COPY vtes-app/pom.xml ./vtes-app/
RUN mvn -B -ntp -Pplatform,production dependency:go-offline

# The platform at the commit of the submodule, into the local Maven repository of this stage: made again only when that changes
COPY llm-vaadin-commons ./llm-vaadin-commons
RUN mvn -B -ntp -Pplatform install -Dmaven.test.skip=true -pl llm-vaadin-commons/protocol,llm-vaadin-commons \
    && rm -rf llm-vaadin-commons/target llm-vaadin-commons/protocol/target

# The app. .git is there for the commit the WAR says it is of (git.properties). What the frontend is built with (Node.js, thousands
# of npm files) is deleted in the same step, so it never gets into the layer.
COPY vtes-cards ./vtes-cards
COPY vtes-dsl ./vtes-dsl
COPY vtes-scripts ./vtes-scripts
COPY vtes-engine ./vtes-engine
COPY vtes-bots ./vtes-bots
COPY vtes-app ./vtes-app
COPY data/decks ./data/decks
COPY .git ./.git
RUN mvn -B -ntp package -Pproduction -DskipTests \
    && mv vtes-app/target/vtes-app-*.war /vtes.war \
    && rm -rf vtes-*/target vtes-app/node_modules "$HOME/.vaadin" "$HOME/.npm" "$HOME/.cache"

FROM jetty:12-jdk25-eclipse-temurin AS runtime

USER root

# Java draws the custom cards: that needs fontconfig, freetype and at least one font
RUN apt-get update \
    && apt-get install -y --no-install-recommends fontconfig libfreetype6 fonts-dejavu-core \
    && rm -rf /var/lib/apt/lists/*

# Claude Code, for the players and assistants that are played by Claude (administrators only): only with the build argument
# CLAUDE_CODE=1 (VTES_CLAUDE_CODE=1 in .env). Its login comes from claude.env when the container starts, never from the image.
ARG CLAUDE_CODE=0
RUN set -e; if [ "$CLAUDE_CODE" = "1" ]; then \
        apt-get update; apt-get install -y --no-install-recommends curl gnupg ca-certificates; \
        install -d -m 0755 /etc/apt/keyrings; \
        curl -fsSL https://downloads.claude.ai/keys/claude-code.asc -o /etc/apt/keyrings/claude-code.asc; \
        gpg --show-keys --with-colons /etc/apt/keyrings/claude-code.asc | grep -q '^fpr:.*:31DDDE24DDFAB679F42D7BD2BAA929FF1A7ECACE:'; \
        echo "deb [signed-by=/etc/apt/keyrings/claude-code.asc] https://downloads.claude.ai/claude-code/apt/stable stable main" \
            > /etc/apt/sources.list.d/claude-code.list; \
        apt-get update; apt-get install -y --no-install-recommends claude-code; \
        rm -rf /var/lib/apt/lists/* /root/.gnupg; \
    fi

USER jetty
WORKDIR $JETTY_BASE
# http-forwarded: behind a reverse proxy the app sees the visitor's address and https
RUN java -jar "$JETTY_HOME/start.jar" --create-startd \
    --add-modules=server,http,http-forwarded,ee11-deploy,ee11-websocket-jakarta,ee11-webapp,ee11-jsp

USER root
# the data folder of the app (the property vtes.data); a volume is mounted on it
ENV VTES_DATA=/var/vtes
RUN mkdir -p /var/vtes && chown jetty:jetty /var/vtes
# no COPY --chmod: it needs BuildKit
COPY docker-entrypoint.sh /usr/local/bin/vtes-entrypoint.sh
RUN chmod 755 /usr/local/bin/vtes-entrypoint.sh

COPY --from=builder /vtes.war $JETTY_BASE/webapps/ROOT.war

EXPOSE 8080

# healthy when the app has started and its database answers (/health); the image has no curl, so bash opens the socket
HEALTHCHECK --interval=15s --timeout=5s --start-period=180s --retries=4 \
    CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080 && printf "GET /health HTTP/1.0\r\nHost: localhost\r\n\r\n" >&3 && head -n1 <&3 | grep -q " 200 "' || exit 1

# starts as root to fix the owner of the data folder, then runs Jetty as jetty, see docker-entrypoint.sh
ENTRYPOINT ["/usr/local/bin/vtes-entrypoint.sh"]
CMD ["java", "-jar", "/usr/local/jetty/start.jar"]
