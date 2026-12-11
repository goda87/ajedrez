# The backend image (ADR-0007). Build from the repository root, since the server compiles libs/chess too:
#   docker build -f server/Dockerfile -t ajedrez-server .

FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY . .
# Only the server and what it depends on are configured and built: no Android SDK or Xcode needed.
RUN ./gradlew --no-daemon --configure-on-demand --no-configuration-cache \
        -Dorg.gradle.jvmargs=-Xmx2g -Pkotlin.daemon.jvmargs=-Xmx2g \
        :server:installDist

FROM eclipse-temurin:21-jre
RUN useradd --system --uid 10001 --home-dir /app ajedrez \
    && mkdir /data && chown ajedrez /data
COPY --from=build /src/server/build/install/server /app
USER ajedrez
# The database lives in the volume; Litestream (phase 5.5) replicates it from there.
ENV PORT=8080 \
    AJEDREZ_DATABASE=/data/ajedrez.db \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+UseSerialGC"
VOLUME /data
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=20s \
    CMD curl -fsS "http://localhost:${PORT:-8080}/health" || exit 1
ENTRYPOINT ["/app/bin/server"]
