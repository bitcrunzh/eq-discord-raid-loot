package eqloot.server.registry.domain;

/** A Discord user within one Discord server, as the registry rules need it (spec 002, R1). */
public record Member(long id, long serverId) {
}
