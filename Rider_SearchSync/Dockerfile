# syntax=docker/dockerfile:1
# Rider_SearchSync: a short-lived batch process (no port, no web server). Run it as a Kubernetes CronJob / Job or from Jenkins;
# the arguments after the image name are the job to run, for example:
#   docker run --rm --env-file sync.env railcab-search-sync --job=uam-user-mongo --mode=INCREMENTAL
# The process exit code is the result of the run (0 ok, 1 failed, 2 invalid, 3 rejected records, 4 safety abort, 5 parity).

# ── Stage 1: Build ───────────────────────────────────────────────────────────────
FROM gradle:8.14.3-jdk21-alpine AS builder
WORKDIR /workspace

COPY settings.gradle .
COPY build.gradle .
RUN --mount=type=cache,target=/root/.gradle \
    gradle dependencies --no-daemon --quiet || true

COPY src/ src/
RUN --mount=type=cache,target=/root/.gradle \
    gradle bootJar --no-daemon -x test

# ── Stage 2: Runtime ──────────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine AS runtime

# Non-root user. /app/drivers is where an operator mounts the JDBC driver of another database (PostgreSQL and MySQL ship in the jar).
RUN addgroup -S railcab && adduser -S sync -G railcab && mkdir -p /app/drivers /app/config && chown -R sync:railcab /app

WORKDIR /app
COPY --from=builder /workspace/build/libs/*.jar app.jar
RUN chown sync:railcab app.jar

USER sync

# JVM memory budget for the container's memory limit. A batch process streams: one chunk of rows and one bulk body (at most
# max-bulk-bytes, 5 MiB by default) are in memory at a time, so a 512m container is plenty. Heap is capped at 55% of the limit; metaspace,
# code cache and direct buffers are bounded so heap + non-heap stays under it. ExitOnOutOfMemoryError makes an OOM a failed run
# (non-zero exit) instead of a hung one.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=55.0 -XX:InitialRAMPercentage=20.0 -XX:MaxMetaspaceSize=160m -XX:ReservedCodeCacheSize=64m -XX:MaxDirectMemorySize=64m -Xss512k -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError -XX:+UseContainerSupport -Djava.net.preferIPv4Stack=true"

# exec: the JVM is PID 1 of the sh -c, receives SIGTERM from the scheduler, and its exit code is the container's.
# "$@" are the container arguments (--job=...). -Dloader.path adds the mounted JDBC drivers to the class path.
ENTRYPOINT ["/bin/sh", "-c", "exec java $JAVA_OPTS -Dloader.path=/app/drivers -jar /app/app.jar \"$@\"", "searchsync"]
CMD ["--list-jobs"]
