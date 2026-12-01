package eqloot.server.registry;

/** The type of a registered character (spec 002, R3). */
public enum CharacterType {
    MAIN,
    ALT,
    /** Same name as one of the member's mains or alts, but a different class (R5). */
    PERSONA
}
