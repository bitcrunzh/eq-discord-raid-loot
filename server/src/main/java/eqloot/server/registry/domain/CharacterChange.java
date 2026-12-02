package eqloot.server.registry.domain;

import java.time.Instant;
import java.util.Objects;

import eqloot.server.registry.ChangeKind;
import eqloot.server.registry.ChangeStatus;
import eqloot.server.registry.CharacterType;
import eqloot.shared.EqClass;

/**
 * A character change that needs an officer's approval (spec 002, R9 to R11), as the registry
 * rules see it. The value is immutable; a decision is a new value handed to
 * {@link CharacterStore#saveChange}.
 *
 * @param id            the change's id, or {@code null} if it has not been saved yet
 * @param proposedType  for {@link ChangeKind#CHANGE_TYPE}, the main or alt type asked for; for
 *                      {@link ChangeKind#ADD}, the type of a new main or alt; otherwise {@code null}
 * @param proposedClass for {@link ChangeKind#CHANGE_CLASS}, the class asked for; for
 *                      {@link ChangeKind#ADD}, the new character's class; otherwise {@code null}
 * @param requestedBy   the id of the member who asked for the change
 * @param decidedBy     the id of the member who decided or withdrew it, or {@code null} while it is
 *                      pending
 * @param reason        why it was rejected, if a reason was given (R11)
 */
public record CharacterChange(Long id, long characterId, ChangeKind kind, CharacterType proposedType,
        EqClass proposedClass, long requestedBy, ChangeStatus status, Long decidedBy, String reason,
        Instant requestedAt, Instant decidedAt) {

    public CharacterChange {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(requestedAt, "requestedAt");
        if (proposedType == CharacterType.PERSONA) {
            throw new IllegalArgumentException("Only main and alt changes need approval (R9)");
        }
        if ((status == ChangeStatus.PENDING) != (decidedBy == null && decidedAt == null)) {
            throw new IllegalArgumentException("A change has a decider and a decision time once it is decided");
        }
    }

    /** A change waiting for approval, not saved yet. */
    static CharacterChange requested(RegisteredCharacter character, ChangeKind kind, CharacterType proposedType,
            EqClass proposedClass, long requestedBy, Instant at) {
        return new CharacterChange(null, character.id(), kind, proposedType, proposedClass, requestedBy,
                ChangeStatus.PENDING, null, null, at, null);
    }

    public boolean isPending() {
        return status == ChangeStatus.PENDING;
    }

    CharacterChange decided(ChangeStatus outcome, long decider, String why, Instant at) {
        return new CharacterChange(id, characterId, kind, proposedType, proposedClass, requestedBy, outcome, decider,
                why, requestedAt, at);
    }
}
