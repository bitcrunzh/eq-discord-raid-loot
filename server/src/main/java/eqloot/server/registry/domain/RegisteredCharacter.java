package eqloot.server.registry.domain;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

import eqloot.server.registry.CharacterState;
import eqloot.server.registry.CharacterType;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;

/**
 * A registered EQ character as the registry rules see it (spec 002). The value is immutable;
 * a change is a new value that is handed to {@link CharacterStore#save}.
 *
 * @param id          the character's id, or {@code null} if it has not been saved yet
 * @param personaOfId the main or alt a persona belongs to, {@code null} for mains and alts
 * @param removedAt   when the character was removed, or {@code null} if it is not (R16)
 */
public record RegisteredCharacter(Long id, long serverId, long memberId, String name, EqClass eqClass, EqRace race,
        CharacterType type, Long personaOfId, CharacterState state, Instant removedAt) {

    public RegisteredCharacter {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(eqClass, "eqClass");
        Objects.requireNonNull(race, "race");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(state, "state");
        if ((type == CharacterType.PERSONA) != (personaOfId != null)) {
            throw new IllegalArgumentException("A persona, and only a persona, belongs to another character");
        }
    }

    /** A main or alt that is not saved yet. */
    static RegisteredCharacter newMainOrAlt(Member member, String name, EqClass eqClass, EqRace race,
            CharacterType type, CharacterState state) {
        return new RegisteredCharacter(null, member.serverId(), member.id(), name, eqClass, race, type, null, state,
                null);
    }

    /** A persona of {@code owner} that is not saved yet; it takes the owner's name (R5). */
    static RegisteredCharacter newPersona(RegisteredCharacter owner, EqClass eqClass, EqRace race,
            CharacterState state) {
        return new RegisteredCharacter(null, owner.serverId(), owner.memberId(), owner.name(), eqClass, race,
                CharacterType.PERSONA, owner.id(), state, null);
    }

    /** The lower-case name used to compare names case-insensitively (R7, R17). */
    public String nameKey() {
        return key(name);
    }

    public boolean isPersona() {
        return type == CharacterType.PERSONA;
    }

    public boolean isRemoved() {
        return removedAt != null;
    }

    /** Whether this is the same saved character as {@code other}. */
    boolean sameAs(RegisteredCharacter other) {
        return other != null && id != null && id.equals(other.id());
    }

    RegisteredCharacter withName(String newName) {
        return new RegisteredCharacter(id, serverId, memberId, newName, eqClass, race, type, personaOfId, state,
                removedAt);
    }

    RegisteredCharacter withType(CharacterType newType) {
        return new RegisteredCharacter(id, serverId, memberId, name, eqClass, race, newType, personaOfId, state,
                removedAt);
    }

    RegisteredCharacter withClass(EqClass newClass) {
        return new RegisteredCharacter(id, serverId, memberId, name, newClass, race, type, personaOfId, state,
                removedAt);
    }

    RegisteredCharacter withState(CharacterState newState) {
        return new RegisteredCharacter(id, serverId, memberId, name, eqClass, race, type, personaOfId, newState,
                removedAt);
    }

    public boolean isPending() {
        return state == CharacterState.PENDING;
    }

    /** Replaces the values a member edits (R3). {@code newPersonaOfId} goes with the type. */
    RegisteredCharacter edited(String newName, EqClass newClass, EqRace newRace, CharacterType newType,
            Long newPersonaOfId) {
        return new RegisteredCharacter(id, serverId, memberId, newName, newClass, newRace, newType, newPersonaOfId,
                state, removedAt);
    }

    RegisteredCharacter removed(Instant at) {
        return new RegisteredCharacter(id, serverId, memberId, name, eqClass, race, type, personaOfId, state, at);
    }

    static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }
}
