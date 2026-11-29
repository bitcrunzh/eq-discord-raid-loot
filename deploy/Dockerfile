# Build from the repository root:
#   docker build -f deploy/Dockerfile -t eq-raid-loot-server .
# or use deploy/docker-compose.yml.

FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle gradle
COPY shared shared
COPY server server
COPY client client
RUN chmod +x gradlew && ./gradlew :server:bootJar --no-daemon -x test

FROM eclipse-temurin:25-jre
RUN groupadd --system app && useradd --system --gid app app
WORKDIR /app
COPY --from=build /src/server/build/libs/eq-raid-loot-server.jar app.jar
USER app
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
