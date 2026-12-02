package eqloot.server.registry;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import eqloot.server.registry.domain.ChangeDetails;
import eqloot.server.registry.domain.CharacterChange;
import eqloot.server.registry.domain.CharacterRegistration;
import eqloot.server.registry.domain.CharacterStore;
import eqloot.server.registry.domain.ConcurrentChangeException;
import eqloot.server.registry.domain.RegisteredCharacter;

/**
 * Registers the EQ characters members own (spec 002). This is the entry point the website and
 * the Discord commands both call, so they behave the same (R2). It holds no rules: each call
 * opens a transaction, hands the work to {@link CharacterRegistration}, and returns the result
 * as {@link CharacterView}s and {@link ChangeView}s.
 *
 * <p>Two requests that race each other are kept apart by the store's locks and the database's
 * unique indexes. A clash, reported as a {@link ConcurrentChangeException} or found when the
 * transaction commits, is returned to the member as a refusal, not an error.
 */
@Service
public class CharacterRegistry {

    private final CharacterRegistration registration;
    private final TransactionTemplate transaction;

    public CharacterRegistry(CharacterStore store, PlatformTransactionManager transactionManager, Clock clock) {
        this.registration = new CharacterRegistration(store, clock);
        this.transaction = new TransactionTemplate(transactionManager);
    }

    /** Adds a main, alt or persona for the member (R3 to R7, R17). */
    public RegistryResult<CharacterView> add(AddCharacter command) {
        Objects.requireNonNull(command, "command");
        return inTransaction(() -> registration.add(command), CharacterRegistry::view);
    }

    /** Replaces the name, class, race and type of one of the member's characters (R3 to R7, R17). */
    public RegistryResult<CharacterView> edit(EditCharacter command) {
        Objects.requireNonNull(command, "command");
        return inTransaction(() -> registration.edit(command), CharacterRegistry::view);
    }

    /**
     * Marks one of the member's characters as removed, with its personas. Removed characters
     * are kept, so past awards still show them (R16).
     */
    public RegistryResult<CharacterView> remove(long serverId, long discordUserId, long characterId) {
        return inTransaction(() -> registration.remove(serverId, discordUserId, characterId),
                CharacterRegistry::view);
    }

    /** Makes one of the member's mains or alts their main, and the old main an alt (R4). */
    public RegistryResult<CharacterView> makeMain(long serverId, long discordUserId, long characterId) {
        return inTransaction(() -> registration.makeMain(serverId, discordUserId, characterId),
                CharacterRegistry::view);
    }

    /** The member's characters that are not removed, including personas (R16). */
    public List<CharacterView> list(long serverId, long discordUserId) {
        return transaction.execute(status -> registration.list(serverId, discordUserId).stream()
                .map(CharacterRegistry::view)
                .toList());
    }

    /**
     * Approves a pending change, which then applies (R10, R11). The caller checks that the
     * Discord user is an officer; here they must be a member of the change's server (R1).
     */
    public RegistryResult<ChangeView> approve(long serverId, long officerDiscordUserId, long changeId) {
        return inTransaction(() -> registration.approve(serverId, officerDiscordUserId, changeId),
                CharacterRegistry::changeView);
    }

    /**
     * Rejects a pending change, with a reason the member sees, or {@code null} for none (R11).
     * The caller checks that the Discord user is an officer.
     */
    public RegistryResult<ChangeView> reject(long serverId, long officerDiscordUserId, long changeId,
            String reason) {
        return inTransaction(() -> registration.reject(serverId, officerDiscordUserId, changeId, reason),
                CharacterRegistry::changeView);
    }

    /** The pending changes of all members in the server, oldest first (R10, R11). */
    public List<ChangeView> pending(long serverId) {
        return transaction.execute(status -> registration.pending(serverId).stream()
                .map(CharacterRegistry::changeView)
                .toList());
    }

    /** The changes the member asked for, pending and decided, oldest first (R10, R11). */
    public List<ChangeView> changes(long serverId, long discordUserId) {
        return transaction.execute(status -> registration.changes(serverId, discordUserId).stream()
                .map(CharacterRegistry::changeView)
                .toList());
    }

    /**
     * Runs one registry call in a transaction, rolled back if the call is refused. A clash with
     * another request made at the same time gives the member a refusal, not an error.
     */
    private <D, V> RegistryResult<V> inTransaction(Supplier<RegistryResult<D>> work, Function<D, V> view) {
        try {
            return transaction.execute(status -> switch (work.get()) {
                case RegistryResult.Success<D> success -> RegistryResult.success(view.apply(success.value()));
                case RegistryResult.Refused<D> refused -> {
                    status.setRollbackOnly();
                    yield RegistryResult.refused(refused.reason());
                }
            });
        } catch (ConcurrentChangeException | DataIntegrityViolationException | ConcurrencyFailureException e) {
            return RegistryResult.refused(ConcurrentChangeException.REASON);
        }
    }

    static CharacterView view(RegisteredCharacter character) {
        return new CharacterView(character.id(), character.name(), character.eqClass(), character.race(),
                character.type(), character.personaOfId(), character.state());
    }

    static ChangeView changeView(ChangeDetails details) {
        CharacterChange change = details.change();
        return new ChangeView(change.id(), change.characterId(), details.characterName(),
                details.requestedByDiscordUserId(), change.kind(), change.proposedType(), change.proposedClass(),
                change.status(), change.reason());
    }
}
