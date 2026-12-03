# ── Stage 1: Build ───────────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /workspace

# Copy Gradle wrapper and dependency descriptors first — layer caches until these change
COPY gradlew .
COPY gradle/ gradle/
COPY settings.gradle .
COPY build.gradle .

# Pre-fetch dependencies so subsequent builds are faster
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon --quiet || true

# Now copy source and build — this layer busts when src changes
COPY src/ src/
RUN ./gradlew bootJar --no-daemon -x test

# ── Stage 2: Runtime ──────────────────────────────────────────────────────────────
FROM eclipse-temurin:21-jre-alpine AS runtime

# Non-root user — avoids running as PID 1 root inside the container
RUN addgroup -S railcab && adduser -S ims -G railcab

WORKDIR /app
COPY --from=builder /workspace/build/libs/*.jar app.jar
RUN chown ims:railcab app.jar

USER ims

# Matches server.port default (IMS_PORT)
EXPOSE 9008

# JVM flags: heap sized as a percentage of the container's memory limit (not a fixed -Xmx) so it
# tracks whatever ops/k8s/deployment.yaml sets, rather than needing to be kept in sync by hand.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75.0 -XX:InitialRAMPercentage=50.0 -Djava.net.preferIPv4Stack=true -XX:+UseContainerSupport"

ENTRYPOINT ["sh", "-c", "java $JAVA_OPTS -jar /app/app.jar"]
