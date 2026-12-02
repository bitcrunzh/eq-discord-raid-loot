package eqloot.server.registry.persistence;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import eqloot.server.registry.ChangeStatus;
import eqloot.server.registry.domain.ChangeDetails;
import eqloot.server.registry.domain.CharacterChange;
import eqloot.server.registry.domain.CharacterStore;
import eqloot.server.registry.domain.ConcurrentChangeException;
import eqloot.server.registry.domain.Member;
import eqloot.server.registry.domain.RegisteredCharacter;

/**
 * Keeps registered characters in PostgreSQL through JPA (spec 002). It must be called inside a
 * transaction, which is the unit of work of the {@link CharacterStore} contract.
 *
 * <p>"Loaded for change" is a pessimistic write lock held until the transaction ends. Every
 * save is flushed at once, so writes reach the database in call order and the unique indexes
 * (R4, R5, R7) are checked then. A unique index violation, or a lock that cannot be taken (for
 * example a deadlock), is reported as a {@link ConcurrentChangeException}.
 */
@Component
public class JpaCharacterStore implements CharacterStore {

    private final DiscordServerRepository servers;
    private final MemberRepository members;
    private final EqCharacterRepository characters;
    private final CharacterChangeRepository changes;

    public JpaCharacterStore(DiscordServerRepository servers, MemberRepository members,
            EqCharacterRepository characters, CharacterChangeRepository changes) {
        this.servers = servers;
        this.members = members;
        this.characters = characters;
        this.changes = changes;
    }

    @Override
    public Optional<Member> findMember(long serverId, long discordUserId) {
        return translated(() -> members.findByServerIdAndDiscordUserId(serverId, discordUserId)
                .map(member -> new Member(member.getId(), member.getServer().getId())));
    }

    @Override
    public Optional<RegisteredCharacter> findForChange(long characterId) {
        return translated(() -> characters.findByIdForUpdate(characterId).map(JpaCharacterStore::toDomain));
    }

    @Override
    public List<RegisteredCharacter> findActiveByName(long serverId, String nameKey) {
        return translated(() -> toDomain(characters.findByServerIdAndNameKeyAndRemovedAtIsNull(serverId, nameKey)));
    }

    @Override
    public List<RegisteredCharacter> findActiveByNameForChange(long serverId, String nameKey) {
        return translated(() -> toDomain(
                characters.findForUpdateByServerIdAndNameKeyAndRemovedAtIsNull(serverId, nameKey)));
    }

    @Override
    public List<RegisteredCharacter> findActivePersonasOf(long characterId) {
        return translated(() -> toDomain(characters.findByPersonaOfIdAndRemovedAtIsNull(characterId)));
    }

    @Override
    public List<RegisteredCharacter> findActiveOfMember(long memberId) {
        return translated(() -> toDomain(characters.findByMemberIdAndRemovedAtIsNull(memberId)));
    }

    @Override
    public RegisteredCharacter save(RegisteredCharacter character) {
        return translated(() -> {
            EqCharacterEntity entity = character.id() == null
                    ? new EqCharacterEntity(servers.getReferenceById(character.serverId()),
                            members.getReferenceById(character.memberId()), character.name(), character.eqClass(),
                            character.race(), character.type())
                    : characters.findById(character.id()).orElseThrow(() -> new IllegalStateException(
                            "Character " + character.id() + " is not stored"));
            copy(character, entity);
            return toDomain(characters.saveAndFlush(entity));
        });
    }

    @Override
    public boolean isApprovalRequired(long serverId) {
        return translated(() -> servers.findById(serverId).map(DiscordServerEntity::isApprovalRequired).orElse(false));
    }

    @Override
    public Optional<CharacterChange> findChangeForChange(long changeId) {
        return translated(() -> changes.findByIdForUpdate(changeId).map(JpaCharacterStore::toDomain));
    }

    @Override
    public List<CharacterChange> findPendingChangesOf(long characterId) {
        return translated(() -> changes.findByCharacterIdAndStatusOrderById(characterId, ChangeStatus.PENDING)
                .stream()
                .map(JpaCharacterStore::toDomain)
                .toList());
    }

    @Override
    public Optional<ChangeDetails> findChangeDetails(long changeId) {
        return translated(() -> changes.findById(changeId).map(JpaCharacterStore::toDetails));
    }

    @Override
    public List<ChangeDetails> findChangesInServer(long serverId, ChangeStatus status) {
        return translated(() -> changes.findWithDetailsByServerIdAndStatus(serverId, status).stream()
                .map(JpaCharacterStore::toDetails)
                .toList());
    }

    @Override
    public List<ChangeDetails> findChangesRequestedBy(long memberId) {
        return translated(() -> changes.findWithDetailsByRequestedById(memberId).stream()
                .map(JpaCharacterStore::toDetails)
                .toList());
    }

    @Override
    public CharacterChange saveChange(CharacterChange change) {
        return translated(() -> {
            CharacterChangeEntity entity = change.id() == null
                    ? new CharacterChangeEntity(characters.getReferenceById(change.characterId()), change.kind(),
                            change.proposedType(), change.proposedClass(),
                            members.getReferenceById(change.requestedBy()), change.requestedAt())
                    : changes.findById(change.id()).orElseThrow(() -> new IllegalStateException(
                            "Change " + change.id() + " is not stored"));
            entity.setStatus(change.status());
            entity.setDecidedBy(change.decidedBy() == null ? null : members.getReferenceById(change.decidedBy()));
            entity.setReason(change.reason());
            entity.setDecidedAt(change.decidedAt());
            return toDomain(changes.saveAndFlush(entity));
        });
    }

    private static CharacterChange toDomain(CharacterChangeEntity entity) {
        MemberEntity decidedBy = entity.getDecidedBy();
        return new CharacterChange(entity.getId(), entity.getCharacter().getId(), entity.getKind(),
                entity.getProposedType(), entity.getProposedClass(), entity.getRequestedBy().getId(),
                entity.getStatus(), decidedBy == null ? null : decidedBy.getId(), entity.getReason(),
                entity.getRequestedAt(), entity.getDecidedAt());
    }

    private static ChangeDetails toDetails(CharacterChangeEntity entity) {
        return new ChangeDetails(toDomain(entity), entity.getCharacter().getName(),
                entity.getRequestedBy().getDiscordUserId());
    }

    private void copy(RegisteredCharacter from, EqCharacterEntity to) {
        if (!to.getMember().getId().equals(from.memberId())) {
            to.setMember(members.getReferenceById(from.memberId()));
        }
        to.setName(from.name());
        to.setEqClass(from.eqClass());
        to.setRace(from.race());
        // The type and its persona_of must change together (ck_eq_character_persona_of).
        to.setType(from.type());
        to.setPersonaOf(from.personaOfId() == null ? null : characters.getReferenceById(from.personaOfId()));
        to.setState(from.state());
        to.setRemovedAt(from.removedAt());
    }

    private static List<RegisteredCharacter> toDomain(List<EqCharacterEntity> entities) {
        return entities.stream().map(JpaCharacterStore::toDomain).toList();
    }

    static RegisteredCharacter toDomain(EqCharacterEntity entity) {
        EqCharacterEntity personaOf = entity.getPersonaOf();
        return new RegisteredCharacter(entity.getId(), entity.getServer().getId(), entity.getMember().getId(),
                entity.getName(), entity.getEqClass(), entity.getRace(), entity.getType(),
                personaOf == null ? null : personaOf.getId(), entity.getState(), entity.getRemovedAt());
    }

    private static <T> T translated(Supplier<T> work) {
        try {
            return work.get();
        } catch (DataIntegrityViolationException | ConcurrencyFailureException e) {
            throw new ConcurrentChangeException(e);
        }
    }
}
