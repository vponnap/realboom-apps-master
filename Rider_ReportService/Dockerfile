# syntax=docker/dockerfile:1
# ------------------------------------------------------------
# Runtime-only image.
#
# The jar is built OUTSIDE Docker: the Jenkins 'Build' stage runs
#   ./gradlew clean build -x test
# in Rider_ReportService before `docker build`, so build/libs/*.jar must exist in the build context
# (the context is the Rider_ReportService folder, `docker build .`).
#
# Do NOT turn this back into an in-image Gradle build: Rider_ReportService depends on the sibling
# Rider_ResilientClient module (settings.gradle includeBuild('../Rider_ResilientClient')), which is
# outside this folder and therefore invisible to a docker build whose context is only this folder.
# The plain jar is disabled in build.gradle, so build/libs holds a single executable boot jar.
# ------------------------------------------------------------
FROM eclipse-temurin:21-jre-alpine

# Non-root user
RUN addgroup -S railcab && \
    adduser -S reports -G railcab

WORKDIR /app

# Timezone + fonts: the PDF generator (OpenPDF/iText) and POI (XLSX auto-sizing, AWT font metrics) need
# fontconfig, freetype and a TrueType font in the image; tzdata sets the report/scheduler zone; curl is used by
# container health checks and operators.
ENV TZ=Asia/Kolkata
RUN apk add --no-cache \
        tzdata \
        fontconfig \
        freetype \
        ttf-dejavu \
        curl \
    && ln -sf /usr/share/zoneinfo/Asia/Kolkata /etc/localtime \
    && echo "Asia/Kolkata" > /etc/timezone

COPY --chown=reports:railcab build/libs/*.jar /app/app.jar

# Generated and uploaded report files are staged here before delivery (file.upload-dir / file.csv-upload-dir).
RUN mkdir -p /reports && chown reports:railcab /reports

USER reports

# Application port
EXPOSE 9122

# JVM configuration (same percentage-based flags as the other Rider services).
# Container memory limit comes from the orchestrator (e.g. --memory=1g). Heap: max 45% / initial 20% of container
# memory; the rest is left for metaspace, code cache, direct buffers (Arrow/Netty for Dremio), thread stacks and
# JVM/native overhead. Report generation (XLSX/PDF) is heap hungry: size the container accordingly (see README).
# java.awt.headless: POI and the PDF stack must never try to open a display.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=45.0 \
-XX:InitialRAMPercentage=20.0 \
-XX:MaxMetaspaceSize=192m \
-XX:ReservedCodeCacheSize=64m \
-XX:MaxDirectMemorySize=128m \
-Xss512k \
-XX:+UseSerialGC \
-XX:+ExitOnOutOfMemoryError \
-XX:+UseContainerSupport \
-Djava.net.preferIPv4Stack=true \
-Djava.awt.headless=true \
-Duser.timezone=Asia/Kolkata"

# Start Spring Boot application
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
