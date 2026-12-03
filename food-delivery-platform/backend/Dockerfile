FROM gradle:8.14.3-jdk21 AS build
WORKDIR /workspace
# Dependencies first, so this layer is reused until the build files change.
COPY build.gradle settings.gradle ./
RUN gradle --no-daemon dependencies > /dev/null
COPY src src
# build = compile, tests and the Spotless format check (what `mvn verify` did).
RUN gradle --no-daemon build

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S app && adduser -S app -G app
USER app
WORKDIR /app
COPY --from=build /workspace/build/libs/customer-backend-*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
