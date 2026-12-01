package eqloot.server.registry;

/** Whether a character can be used yet (spec 002, R10). */
public enum CharacterState {
    ACTIVE,
    /** Added while approval is required and not yet approved by an officer. */
    PENDING
}
