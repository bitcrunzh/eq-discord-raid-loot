package eqloot.server.registry.domain;

import java.util.List;
import java.util.Optional;

/**
 * The storage the registry rules need (spec 002). One registry call is one unit of work: the
 * caller opens it before calling {@link CharacterRegistration} and ends it afterwards.
 *
 * <p>Characters "loaded for change" cannot be changed by anyone else until the unit of work
 * ends, so, for example, no persona is added to a character while it is renamed or removed
 * (R5). If the store finds that another unit of work changed the same characters at the same
 * time, or would break a uniqueness rule (R4, R5, R7), it throws
 * {@link ConcurrentChangeException}.
 */
public interface CharacterStore {

    /** The member for this Discord user in this server, if they are one (R1). */
    Optional<Member> findMember(long serverId, long discordUserId);

    /** A character by id, removed or not, loaded for change. */
    Optional<RegisteredCharacter> findForChange(long characterId);

    /** Characters in the server, not removed, whose name key is {@code nameKey} (R7, R17). */
    List<RegisteredCharacter> findActiveByName(long serverId, String nameKey);

    /** Like {@link #findActiveByName}, but loaded for change (R5). */
    List<RegisteredCharacter> findActiveByNameForChange(long serverId, String nameKey);

    /** The personas of a character that are not removed (R5). */
    List<RegisteredCharacter> findActivePersonasOf(long characterId);

    /** A member's characters that are not removed, personas included (R16). */
    List<RegisteredCharacter> findActiveOfMember(long memberId);

    /**
     * Adds the character if it has no id, or replaces the stored values otherwise. The write is
     * done at once, in call order, and the saved character, with its id, is returned.
     */
    RegisteredCharacter save(RegisteredCharacter character);
}
