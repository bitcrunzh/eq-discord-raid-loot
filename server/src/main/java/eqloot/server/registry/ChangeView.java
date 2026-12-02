package eqloot.server.registry;

import eqloot.shared.EqClass;

/**
 * A character change that needs, or had, an officer's approval, as shown to members and
 * officers (spec 002, R10, R11). {@code characterName} is the character's current name.
 * {@code proposedType} and {@code proposedClass} are what was asked for, and {@code null} when
 * the change does not touch them. {@code reason} is the reason given for a rejection, if any.
 */
public record ChangeView(long id, long characterId, String characterName, long requestedByDiscordUserId,
        ChangeKind kind, CharacterType proposedType, EqClass proposedClass, ChangeStatus status, String reason) {
}
