package eqloot.server.registry.domain;

import java.util.Objects;

/**
 * A character change with what members and officers need to see it (spec 002, R10, R11): the
 * character's current name and the Discord user who asked for the change.
 */
public record ChangeDetails(CharacterChange change, String characterName, long requestedByDiscordUserId) {

    public ChangeDetails {
        Objects.requireNonNull(change, "change");
        Objects.requireNonNull(characterName, "characterName");
    }
}
