# 000 Product overview and architecture: Tasks

Status: Approved
Plan: ./plan.md

Project skeleton. Each task ends with a green `./gradlew build`.

- [x] T1: Add the Gradle wrapper, `settings.gradle.kts` with `shared`, `server` and
  `client`, a root `build.gradle.kts` and `gradle/libs.versions.toml`. Java 25 toolchain.
- [ ] T2: Remove the plain-Java IntelliJ module files (`.idea/*.iml`, `modules.xml`) so
  IntelliJ imports the project from Gradle instead. (Left to Brian: delete them and
  re-open the project as a Gradle project.)
- [x] T3: `shared`: empty package `eqloot.shared` with one sample record and a unit test.
- [x] T4: `server`: Spring Boot 4 app with an actuator health endpoint and a context test.
- [x] T5: `server`: PostgreSQL connection and Flyway with an empty `V1__baseline.sql`.
  Integration test with Testcontainers.
- [x] T6: `server`: JDA bot that logs in with `DISCORD_BOT_TOKEN` and registers a `/ping`
  slash command (in `DISCORD_DEV_GUILD_ID` when set, otherwise globally). The bot is disabled when no token is set, so tests
  run without Discord.
- [x] T7: `client`: `main` class that reads a config file and prints its settings, with a
  unit test for config parsing.
- [x] T8: `deploy/`: multi-stage `Dockerfile` for the server, `docker-compose.yml`
  (server + PostgreSQL 17) and `.env.example` with every variable from the plan.
- [x] T9: GitHub Actions workflow that runs `./gradlew build` on pushes and pull requests.
- [x] T10: Update `CLAUDE.md` with build, test and run commands.
