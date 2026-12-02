# 002 Character registration: Plan

Status: Approved
Spec: ./spec.md

## Approach
One application service, `CharacterRegistry`, holds every rule in the spec. The website
and the Discord commands are thin adapters that call it, so both behave the same (R2,
AC11). Per-server settings live in the database and are changed by officers. Login uses
Discord OAuth2. Discord roles are always checked through the bot, so an officer change in
Discord takes effect straight away.

### Layers (owner decision, 2026-12-01)
Business logic is kept separate from the database, so that storage can change without
touching the rules:
- **Domain** (`eqloot.server.registry.domain`): plain Java, no Spring, JPA or Jakarta
  types. It holds the character model and every rule (R3–R10, R16, R17), and declares the
  storage it needs as a port interface (for example `CharacterStore`).
- **Application service** (`CharacterRegistry`): the Spring entry point used by the
  adapters. It opens the transaction, calls the domain, and returns results. It holds no
  rules itself.
- **Persistence adapter** (`eqloot.server.registry.persistence`): the JPA entities and
  Spring Data repositories, plus an implementation of the port that maps between entities
  and the domain model. Locking and unique-index errors are handled here and reported to
  the domain in domain terms.
- An architecture test checks that the domain package doesn't depend on Spring, JPA,
  Jakarta or the persistence package.

## Components touched
shared (EQ classes, races and valid combinations), server-core (registry, approvals,
roster cleanup), server-web (login and pages), server-bot (`/char`, `/config`, approval
buttons), server-persistence (migrations V2 and V3).

## Data model (Flyway `V2__servers_members_characters.sql`, `V3__character_change_withdrawn.sql`)
- **discord_server**: id (Discord guild snowflake), name, officer_role_id, loot_role_id,
  officer_channel_id, approval_required (default false), joined_at. A row is created when
  the bot joins a server and kept for its history if the bot leaves.
- **member**: id, server_id, discord_user_id, display_name. Unique (server_id,
  discord_user_id). A Discord user in two servers is two members (R1, AC16).
- **eq_character**: id, server_id, member_id, name, name_key (lower case), eq_class, race,
  type (MAIN / ALT / PERSONA), persona_of_id (for personas), state (ACTIVE / PENDING),
  removed_at.
  - Unique (server_id, name_key) for active, non-persona characters (R7).
  - Unique (member_id) where type = MAIN and active (R4).
  - Unique (server_id, name_key, eq_class) for active characters, so a persona can't
    repeat a class (R5).
- **character_change**: id, character_id, kind (ADD / CHANGE_TYPE / CHANGE_CLASS),
  proposed_type, proposed_class, requested_by, status (PENDING / APPROVED / REJECTED /
  WITHDRAWN), decided_by, reason, requested_at, decided_at, discord_message_id.
  WITHDRAWN is added in V3 (owner decision, 2026-12-02): a change closed because its
  character was removed is withdrawn, not rejected.
- **roster_import**: id, server_id, uploaded_by, uploaded_at, names (text array). Kept so
  a cleanup can be reviewed and confirmed later.

Characters are never deleted, only marked removed (R16). Awards (spec 001) point at the
character id.

## Domain rules
- `EqClass` and `EqRace` enums and a `RaceClassRules` table in `shared`, covering every
  class and race on live servers. The table is checked against the official race/class
  chart in a unit test.
- `CharacterRegistry` methods: `add`, `edit`, `remove`, `makeMain`, `list`, `move`
  (officer), `approve`, `reject`. Each checks R3–R10 and returns a result or a refusal
  with a reason that both adapters show as is.
- When approval is required (R9), `add` saves the character as PENDING, and changing type
  or class saves a `character_change` while the character keeps its current values (R10).
  Other edits apply at once.
- Making a character main demotes the old main to alt in the same transaction (R4). With
  approval on, the demotion happens when the change is approved.
- The 001 port `CharacterDirectory` is implemented on top of the registry. It returns
  active characters only.

## Website
- Spring Security OAuth2 login with Discord as a custom provider. Scopes: `identify` and
  `guilds`. After login, the user's servers are matched with `discord_server` rows, and a
  user who shares none with the bot is refused (R1, AC1).
- Officer status comes from the bot: the member's roles in that server are read through
  JDA and cached for 60 seconds.
- Server-rendered Thymeleaf pages, with htmx for inline add, edit and remove. CSRF
  protection stays on, and htmx sends the token as a header.
  - `/` lists the servers the user can pick.
  - `/s/{server}/characters` shows my characters, including pending ones and their status.
  - `/s/{server}/officer/pending` lists pending changes with approve and reject.
  - `/s/{server}/officer/members` lists all characters and lets an officer move one.
  - `/s/{server}/officer/roster` uploads a roster dump and shows the cleanup.
  - `/s/{server}/officer/settings` holds the roles, channel and approval required.

## Discord
- `/char add name class race type [persona-of]`, `/char edit`, `/char remove`,
  `/char list [member]`. Class and race use autocomplete, filtered to valid combinations.
  Name arguments autocomplete from the member's own characters. Replies are ephemeral.
- `/config officer-role`, `/config loot-role`, `/config officer-channel` and
  `/config approval on|off`. Before an officer role is set, only Discord users with the
  Manage Server permission can run `/config`. Afterwards, officers can too.
- A pending change posts a message in the officer channel with Approve and Reject
  buttons. Reject opens a modal for the reason. The member gets a DM with the outcome,
  and if DMs are closed it shows on their website page instead (R11, AC15).

## Roster cleanup
- A parser for the `/outputfile guild` file takes the name from the first tab-separated
  column and ignores the other columns. It is checked against your sample once you send
  it (spec Q1).
- The cleanup compares names only (R13). It lists active, registered names missing from
  the dump with checkboxes (R14), and dump names nobody has registered (R15). Confirming
  marks the ticked characters as removed, along with their personas.
- Upload happens on the website for now. Sending the dump from the client comes with the
  client work in spec 003.

## Technology choices
Spring Security OAuth2 client, Thymeleaf with htmx (served from the jar, no CDN), and JDA
interactions (autocomplete, buttons, modals). Postgres partial unique indexes enforce the
one-owner and one-main rules even under concurrent requests.

## Risks and alternatives
- **Discord login needs a public HTTPS callback URL** in production. Locally,
  `http://localhost:8080` works for testing.
- **Race/class table errors** would block valid characters. The table is data in one
  place with a test, so it's easy to fix.
- **DMs can fail** when members block DMs from server members, which is why the outcome
  also shows on the website.

## Test strategy
- `CharacterRegistry` unit tests, one or more per AC (AC2–AC10, AC12–AC15).
- Repository integration tests with Testcontainers for the unique indexes and server
  separation (AC16).
- A web test with a mocked OAuth2 login for refusal, my characters and officer-only
  pages (AC1, AC20).
- Roster parser and cleanup tests (AC17–AC19).
- A Discord adapter test: `/char add` calls the registry with the same arguments as the
  web form (AC11).
