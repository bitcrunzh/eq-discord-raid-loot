package eqloot.server.registry;

import eqloot.shared.EqClass;
import eqloot.shared.EqRace;

/**
 * A member's request to add a character (spec 002, R3). For a persona, {@code name} is the
 * name of one of the member's own mains or alts (R5).
 */
public record AddCharacter(long serverId, long discordUserId, String name, EqClass eqClass, EqRace race,
        CharacterType type) {
}
