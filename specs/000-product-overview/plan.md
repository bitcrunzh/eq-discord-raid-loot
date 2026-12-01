# 000 Product overview and architecture: Plan

Status: Approved
Spec: ./spec.md

## Approach
One Git repository with three Gradle subprojects: a shared library, the server and the
client. The server is a single Spring Boot application that runs the Discord bot, the
website and the client API, packaged as one Docker image and run with Docker Compose next
to a PostgreSQL container. The client is a small Java desktop program for Windows that
tails EQ logs and talks to the server over HTTPS.

## Repository layout
```
eq-discord-raid-loot/
  CLAUDE.md
  specs/
  settings.gradle.kts, build.gradle.kts, gradle/libs.versions.toml
  shared/   # event and API types used by both client and server
  server/   # Spring Boot app: bot, website, API, persistence
  client/   # EQ client agent (log tailer + feature modules)
  deploy/   # Dockerfile, docker-compose.yml, .env.example
```

## Components

### Server (Docker)
- **Core domain**: pure Java, no framework types. Loot sessions, rolls, tiers, awards,
  characters. Fully unit-testable with a fake clock and a seeded random source.
- **Discord bot**: JDA, using slash commands, buttons, select menus and embeds. Translates
  Discord interactions into domain commands and domain events into Discord messages.
- **Website**: Spring MVC with server-rendered Thymeleaf pages and htmx for interactivity,
  so there is no separate JavaScript build. Login with Discord (OAuth2) through Spring
  Security. Pages: my characters, loot history, client token.
- **Client API**: REST endpoints under `/api/client/**` that the client posts events to,
  authenticated with a per-member token issued on the website.
- **Persistence**: PostgreSQL, Spring Data JPA, schema migrations with Flyway.

### Client (Windows, on the EQ machine)
- Plain Java program that runs in the system tray. Config file holds the EQ log folder,
  the active character and the server URL and token.
- **Log tailer**: follows `eqlog_<Character>_<server>.txt`, remembers the last offset so
  lines are never sent twice, and hands each line to the registered modules.
- **Module interface**: each feature is a module that receives log lines and may send
  events. First module: loot intake (spec 003). Planned modules: DPS parser, triggers.
- Packaged with `jpackage` as a Windows installer with a bundled Java runtime, so members
  don't have to install Java.

### Shared
- Event types sent from client to server (for example `LootDumpPosted`, `ItemLooted`)
  and the API request and response types, as Java records.

## Technology choices
| Area           | Choice                                   | Why |
|----------------|------------------------------------------|-----|
| Language       | Java 25 (LTS) toolchain                  | Matches the IntelliJ setup; LTS for the Docker image. Builds fine with your JDK 26. |
| Build          | Gradle, Kotlin DSL, version catalog      | Good multi-project support and IntelliJ integration. |
| Server         | Spring Boot 4                            | Web, security, scheduling, DB and config in one stack. |
| Discord        | JDA 6                                    | The most widely used Java Discord library. |
| Website        | Thymeleaf + htmx                         | Simple pages, no front-end build. |
| Auth           | Discord OAuth2 (website), member tokens (client) | Members already have Discord accounts. |
| Database       | PostgreSQL 17 + Flyway                   | Reliable, easy to run in Docker. |
| Tests          | JUnit 5, AssertJ, Testcontainers         | Real PostgreSQL in integration tests. |
| Packaging      | Docker multi-stage build, Docker Compose; jpackage for the client | |

## Configuration and secrets
All secrets come from environment variables, set in a git-ignored `deploy/.env`:
`DISCORD_BOT_TOKEN`, `DISCORD_CLIENT_ID`, `DISCORD_CLIENT_SECRET`, `DB_URL`, `DB_USER`,
`DB_PASSWORD`, `PUBLIC_BASE_URL`, and optionally `DISCORD_DEV_GUILD_ID` (registers slash
commands instantly in one test server during development).

The bot can serve several Discord servers. Per-server settings (officer role, loot role,
approval required, officer and loot channels) are stored in the database in a
`DiscordServerSettings` table and changed by officers with `/config` commands or on the
website. Every guild-owned record (members' characters, loot sessions, awards) carries
the Discord server id.
A committed `deploy/.env.example` lists them without values.

## Risks and alternatives
- **Hosting: Synology NAS with Docker** (spec 000, decision of 2026-12-01). Discord OAuth
  needs a public HTTPS URL. Two configurable modes:
  - *External proxy* (default): the NAS's reverse proxy (or any other) terminates HTTPS
    with Let's Encrypt and forwards to the server on plain HTTP. The server honours
    `X-Forwarded-*` headers so redirect URLs are correct.
  - *Built-in*: an optional Caddy container in the Compose file (a Compose profile)
    obtains the Let's Encrypt certificate and proxies to the server. Turned on by setting
    the public host name in `.env`.
- **NAS CPU**: some Synology models are ARM. The Docker image should be built for both
  amd64 and arm64.
- **Java desktop client size**: a bundled runtime makes the installer about 50 MB. That's
  acceptable for a guild tool.
- **Alternative**: Kotlin or TypeScript would also work. Java is chosen to match the
  existing IntelliJ setup.

## Build order
1. Gradle skeleton, `shared`, empty server and client, Docker Compose with PostgreSQL.
2. Spec 002 (character registration), since rolling depends on characters.
3. Spec 001 (loot rolls), with manual item entry.
4. Spec 004 (item stats), then spec 003 (loot intake from the log).
