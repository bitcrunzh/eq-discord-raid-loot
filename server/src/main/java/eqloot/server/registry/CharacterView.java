package eqloot.server.registry;

import eqloot.shared.EqClass;
import eqloot.shared.EqRace;

/**
 * A registered character as shown to members and adapters. {@code personaOfId} is the id of
 * the main or alt a persona belongs to, and {@code null} for mains and alts.
 */
public record CharacterView(long id, String name, EqClass eqClass, EqRace race, CharacterType type, Long personaOfId,
        CharacterState state) {
}
