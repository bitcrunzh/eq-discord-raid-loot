package eqloot.server.registry;

/** Where a character change is in the approval flow (spec 002, R10, R11). */
public enum ChangeStatus {
    PENDING,
    APPROVED,
    REJECTED,
    /** Closed without a decision on the change itself, because its character was removed. */
    WITHDRAWN
}
