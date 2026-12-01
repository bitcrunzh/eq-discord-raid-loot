-- Spec 002 (character registration): Discord servers, members, characters, pending
-- changes and roster imports.

-- A Discord server (guild) that uses the bot. The id is the Discord snowflake. Rows are
-- kept when the bot leaves, for history.
CREATE TABLE discord_server (
    id                 BIGINT       PRIMARY KEY,
    name               VARCHAR(100) NOT NULL,
    officer_role_id    BIGINT,
    loot_role_id       BIGINT,
    officer_channel_id BIGINT,
    approval_required  BOOLEAN      NOT NULL DEFAULT FALSE,
    joined_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- A Discord user within one server. The same user in two servers is two members (R1, AC16).
CREATE TABLE member (
    id              BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    server_id       BIGINT       NOT NULL REFERENCES discord_server (id),
    discord_user_id BIGINT       NOT NULL,
    display_name    VARCHAR(100) NOT NULL,
    CONSTRAINT uq_member_server_user UNIQUE (server_id, discord_user_id)
);

-- A registered EQ character: main, alt or persona. Characters are never deleted, only
-- marked removed (R16).
CREATE TABLE eq_character (
    id            BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    server_id     BIGINT      NOT NULL REFERENCES discord_server (id),
    member_id     BIGINT      NOT NULL REFERENCES member (id),
    name          VARCHAR(64) NOT NULL,
    name_key      VARCHAR(64) NOT NULL,
    eq_class      VARCHAR(32) NOT NULL,
    race          VARCHAR(32) NOT NULL,
    type          VARCHAR(16) NOT NULL,
    persona_of_id BIGINT      REFERENCES eq_character (id),
    state         VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    removed_at    TIMESTAMPTZ,
    CONSTRAINT ck_eq_character_type CHECK (type IN ('MAIN', 'ALT', 'PERSONA')),
    CONSTRAINT ck_eq_character_state CHECK (state IN ('ACTIVE', 'PENDING')),
    CONSTRAINT ck_eq_character_persona_of CHECK ((type = 'PERSONA') = (persona_of_id IS NOT NULL))
);

CREATE INDEX ix_eq_character_server ON eq_character (server_id);
CREATE INDEX ix_eq_character_member ON eq_character (member_id);
CREATE INDEX ix_eq_character_persona_of ON eq_character (persona_of_id);

-- R7: a name (apart from personas of it) belongs to one member per server. Pending
-- characters count too, so two members cannot both claim a name while waiting.
CREATE UNIQUE INDEX uq_eq_character_name
    ON eq_character (server_id, name_key)
    WHERE type <> 'PERSONA' AND removed_at IS NULL;

-- R4: a member has at most one active main.
CREATE UNIQUE INDEX uq_eq_character_one_main
    ON eq_character (member_id)
    WHERE type = 'MAIN' AND state = 'ACTIVE' AND removed_at IS NULL;

-- R5: a persona cannot repeat the class of its character or of another persona.
CREATE UNIQUE INDEX uq_eq_character_name_class
    ON eq_character (server_id, name_key, eq_class)
    WHERE removed_at IS NULL;

-- A change that waits for an officer's approval (R9, R10, R11).
CREATE TABLE character_change (
    id                 BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    character_id       BIGINT       NOT NULL REFERENCES eq_character (id),
    kind               VARCHAR(16)  NOT NULL,
    proposed_type      VARCHAR(16),
    proposed_class     VARCHAR(32),
    requested_by       BIGINT       NOT NULL REFERENCES member (id),
    status             VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    decided_by         BIGINT       REFERENCES member (id),
    reason             VARCHAR(500),
    requested_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    decided_at         TIMESTAMPTZ,
    discord_message_id BIGINT,
    CONSTRAINT ck_character_change_kind CHECK (kind IN ('ADD', 'CHANGE_TYPE', 'CHANGE_CLASS')),
    CONSTRAINT ck_character_change_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_character_change_proposed_type CHECK (proposed_type IN ('MAIN', 'ALT', 'PERSONA'))
);

CREATE INDEX ix_character_change_character ON character_change (character_id);
CREATE INDEX ix_character_change_pending ON character_change (status) WHERE status = 'PENDING';

-- An uploaded guild roster dump, kept so a cleanup can be reviewed and confirmed later
-- (R12-R15).
CREATE TABLE roster_import (
    id          BIGINT      GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    server_id   BIGINT      NOT NULL REFERENCES discord_server (id),
    uploaded_by BIGINT      NOT NULL REFERENCES member (id),
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    names       TEXT[]      NOT NULL
);

CREATE INDEX ix_roster_import_server ON roster_import (server_id);
