# syntax=docker/dockerfile:1
# Runtime-only image. The jar is built OUTSIDE Docker (CI runs `./gradlew clean build -x test` first),
# exactly like the other Rider services, because this service depends on the sibling Rider_ResilientClient
# module (which also provides the config client) through a Gradle composite build
# (settings.gradle includeBuild('../Rider_ResilientClient')) and a
# `docker build` whose context is only this folder cannot see that sibling. build/libs holds a single boot jar
# (the plain jar is disabled in build.gradle).
FROM eclipse-temurin:21-jre-alpine

# Non-root user — avoids running as PID 1 root inside the container
RUN addgroup -S railcab && adduser -S train -G railcab

WORKDIR /app
COPY --chown=train:railcab build/libs/*.jar app.jar

USER train

# Matches server.port default (TRAIN_PORT)
EXPOSE 9118

# JVM flags: heap sized as a percentage of the container's memory limit (not a fixed -Xmx) so it
# tracks whatever ops/k8s/deployment.yaml sets, rather than needing to be kept in sync by hand.
# -XX:+UseContainerSupport is JDK 21's default already; kept explicit for documentation -- it's
# also what makes Runtime.availableProcessors() (PasswordService's bcrypt worker-pool size) read
# the CONTAINER's CPU limit rather than the node's, so that pool sizes predictably regardless of
# which node a pod lands on. Unlike some of this platform's other, I/O-bound services, the CPU
# *limit* here must stay set for that reason -- don't drop it even though it caps throughput.
# JVM memory budget for the container's --memory limit (e.g. 512m, 384m for the registry). A fixed
# -Xmx512m (or 75%) inside a 512m container leaves no room for non-heap memory, so the container
# was OOM-killed (exit 137) and restarted. Heap is capped at 45% of the limit; metaspace, code
# cache and direct (Netty) buffers are bounded so heap + non-heap stays under it.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=45.0 -XX:InitialRAMPercentage=20.0 -XX:MaxMetaspaceSize=160m -XX:ReservedCodeCacheSize=64m -XX:MaxDirectMemorySize=64m -Xss512k -XX:+UseSerialGC -XX:+ExitOnOutOfMemoryError -XX:+UseContainerSupport -Djava.net.preferIPv4Stack=true"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
