# EQ Discord Raid Loot

A Discord bot and website that help an EverQuest guild hand out raid loot with tiered
`/random 100` rolls, fed by data picked up automatically from the EQ client.

## Architecture (see specs/000-product-overview/spec.md)

- **client/**: a small agent that runs on the EverQuest machine. It tails EQ log files
  (and other triggerable outputs) and sends parsed events to the server.
- **server/**: one Docker container that runs the Discord bot, the website and the API,
  backed by a database.
- **shared/**: types used by both client and server.
- Stack: Java 25, Gradle (Kotlin DSL), Spring Boot 4, JDA 6, PostgreSQL 17 + Flyway.
  Details in `specs/000-product-overview/plan.md`. Base package `eqloot`.

## Build and run

- Build and run all tests: `./gradlew build` (Windows: `gradlew.bat build`). Server tests
  use Testcontainers, so Docker must be running.
- Run the server locally: start PostgreSQL (for example `docker compose -f
  deploy/docker-compose.yml up -d db`), then `./gradlew :server:bootRun`. Health check:
  http://localhost:8080/actuator/health
- Run the whole stack in Docker: copy `deploy/.env.example` to `deploy/.env`, fill it in,
  then `docker compose up -d --build` in `deploy/`.
- Run the client: copy `client/client.properties.example` to `client/client.properties`,
  then `./gradlew :client:run --args=client.properties`.
- The Discord bot starts only when `DISCORD_BOT_TOKEN` is set. Set `DISCORD_DEV_GUILD_ID`
  to a test server so slash commands appear instantly.
- Database changes go in new Flyway migrations (`server/src/main/resources/db/migration`,
  `V<n>__description.sql`). Never edit an applied migration.

## Process: spec-driven development

No code without a spec. Every feature lives in `specs/NNN-short-name/`:

1. `spec.md`: **what and why**. User stories, rules, acceptance criteria, open questions.
   No technology choices.
2. `plan.md`: **how**. Components, data model, interfaces, tech choices, risks.
3. `tasks.md`: **steps**. Small, ordered, checkable tasks, each one traceable to the spec.

Rules:
- Each document moves through `Draft` → `Review` → `Approved`. Write the next document
  only after the previous one is `Approved` by the project owner.
- Implement from `tasks.md` only, following the task workflow below. Tick tasks off as
  they are done.
- If implementation reveals the spec is wrong, update the spec first, then the code.
- Acceptance criteria in `spec.md` become tests.
- Start new features from `specs/_templates/`. Number them in order (`002-…`, `003-…`).
- Keep `specs/README.md` (the feature index) up to date.

## Task workflow (agents)

Every task in an approved `tasks.md` is a GitHub issue titled `NNN-Tn: …`, attached as a
sub-issue to the feature's tracking issue (`NNN: <feature>`). The task line in `tasks.md`
carries its issue number, for example `T3 (#4):`. Tasks are done one at a time, in order, by three separate agents
in `.claude/agents/`, coordinated by the main session (the orchestrator):

1. **Branch**: the orchestrator creates `task/NNN-Tn-short-name` from `main`.
2. **Acceptance tests**: `acceptance-test-writer` writes tests for the task's acceptance
   criteria from the spec and plan only, and commits them. It never sees the
   implementation. Tasks without acceptance criteria skip this step.
3. **Implementation**: `task-implementer` implements the task until `./gradlew build` is
   green, without changing the acceptance tests.
4. **Review**: `code-reviewer` reviews the diff for scope, spec and architecture
   compliance, and quality, and returns APPROVED or CHANGES REQUESTED with numbered
   findings.
5. **Fix loop**: the orchestrator passes the review findings verbatim to a new
   `task-implementer` run, then reviews again. At most 3 rounds; after that the
   orchestrator stops and asks the project owner.
6. **Pull request**: the orchestrator opens a PR titled `NNN-Tn: <task>` with
   `Closes #<issue>`, and posts each review round on the PR as a comment, so the history
   is visible. The project owner merges.

Agents must not take on work from other tasks. Anything they notice outside the task's
scope goes in their report, and the orchestrator adds it as a new issue if needed.

## Conventions

- Glossary terms (main, box, alt, tier, roll window) are defined in
  `specs/000-product-overview/spec.md` and must be used consistently.
- Never commit secrets (Discord tokens, DB passwords). Use environment variables and `.env`
  files, which are git-ignored.
- Ask the project owner before committing, pushing or opening a PR.
