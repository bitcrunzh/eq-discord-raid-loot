package eqloot.server.registry;

import eqloot.shared.EqClass;
import eqloot.shared.EqRace;

/**
 * A member's edit of one of their characters. The values replace all of the character's
 * current name, class, race and type (spec 002, R3).
 */
public record EditCharacter(long serverId, long discordUserId, long characterId, String name, EqClass eqClass,
        EqRace race, CharacterType type) {
}
