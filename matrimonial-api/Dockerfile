# syntax=docker/dockerfile:1
# ------------------------------------------------------------
# Runtime-only image.
#
# The jar is built OUTSIDE Docker: the CI 'Build' stage runs
#   ./gradlew clean build -x test
# in matrimonial-api before `docker build`, so build/libs/*.jar must exist in the build context
# (the context is the matrimonial-api folder, `docker build .`).
#
# Do NOT turn this back into an in-image Gradle build: matrimonial-api depends on the sibling
# Rider_ResilientClient module (settings.gradle includeBuild('../Rider_ResilientClient')), which is
# outside this folder and therefore invisible to a docker build whose context is only matrimonial-api.
# ------------------------------------------------------------
FROM bellsoft/liberica-openjdk-alpine:21

WORKDIR /app

COPY build/libs/*.jar /app/app.jar

ENV JAVA_TOOL_OPTIONS="-XX:InitialRAMPercentage=25 -XX:MaxRAMPercentage=75 -XX:+UseG1GC"

EXPOSE 9004

CMD ["java", "-jar", "/app/app.jar"]
