# 002 Character registration: Tasks

Status: Approved
Plan: ./plan.md

Each task is done when its tests pass and `./gradlew build` is green.

### Domain
- [x] T1 (#2): `EqClass`, `EqRace` and `RaceClassRules` in `shared`, with a test of the full
  race/class chart. (R6; AC7)
- [x] T2 (#3): Flyway V2 with `discord_server`, `member`, `eq_character`, `character_change`
  and `roster_import`, plus JPA entities and repositories. Integration tests for the
  unique indexes. (R4, R5, R7; AC16)
- [ ] T3 (#4): `CharacterRegistry.add`, `edit`, `remove`, `makeMain` and `list` with approval
  off. (R3–R7, R16, R17; AC2–AC8, AC10, AC12)
- [ ] T4 (#5): Approval flow: pending characters and changes, `approve`, `reject` with reason,
  and old values kept until approval. (R9, R10; AC13–AC15)
- [ ] T5 (#6): Officer `move`, which moves the character with its personas. (R8; AC9)
- [ ] T6 (#7): `CharacterDirectory` adapter for spec 001, returning active characters only.

### Server settings and permissions
- [ ] T7 (#8): Create a `discord_server` row on bot join. Settings service. Role lookup through
  JDA with a 60-second cache.
- [ ] T8 (#9): `/config` commands, allowed for Manage Server until an officer role is set, then
  for officers too.

### Discord
- [ ] T9 (#10): `/char add|edit|remove|list` with class and race autocomplete. (R2; AC11)
- [ ] T10 (#11): Officer channel messages with Approve and Reject buttons, a reject reason
  modal, and a DM to the member. (R11)

### Website
- [ ] T11 (#12): Discord OAuth2 login and refusal when the user shares no server with the bot.
  Server picker. (R1; AC1)
- [ ] T12 (#13): My characters page with htmx add, edit and remove, showing pending status.
  (R2, R10; AC11)
- [ ] T13 (#14): Officer pages: pending changes, all members' characters with move, and
  settings. (R8, R9, R11; AC20)

### Roster cleanup
- [ ] T14 (#15): Roster dump parser, checked against the Frostreaver sample once provided.
  (R12; Q1)
- [ ] T15 (#16): Cleanup page: upload, missing and unclaimed lists, confirm with checkboxes.
  (R13–R15; AC17–AC20)

### Docs
- [ ] T16 (#17): Update `CLAUDE.md` and `deploy/.env.example` with setup for the Discord
  application (OAuth2 redirect URL, bot invite scopes and permissions).
