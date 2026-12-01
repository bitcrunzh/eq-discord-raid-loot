package eqloot.server.registry.persistence;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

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

    public JpaCharacterStore(DiscordServerRepository servers, MemberRepository members,
            EqCharacterRepository characters) {
        this.servers = servers;
        this.members = members;
        this.characters = characters;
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
