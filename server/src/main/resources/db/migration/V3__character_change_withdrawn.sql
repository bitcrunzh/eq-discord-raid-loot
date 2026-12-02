-- Spec 002 (plan: character_change): a change closed because its character was removed is
-- WITHDRAWN, not REJECTED (owner decision 2026-12-02).
ALTER TABLE character_change DROP CONSTRAINT ck_character_change_status;
ALTER TABLE character_change
    ADD CONSTRAINT ck_character_change_status CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'WITHDRAWN'));
