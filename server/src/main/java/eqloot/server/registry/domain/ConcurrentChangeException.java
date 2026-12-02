package eqloot.server.registry.domain;

/**
 * Thrown by a {@link CharacterStore} when another registry call changed the same characters
 * at the same time, so this one cannot be completed. The member is told {@link #REASON}.
 */
public class ConcurrentChangeException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** What the member is told when their change clashes with another one. */
    public static final String REASON = "Your change clashed with another change made at the same time. "
            + "Check your characters and try again. If a name is registered by another member, contact an officer.";

    public ConcurrentChangeException(Throwable cause) {
        super(REASON, cause);
    }
}
