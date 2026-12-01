package eqloot.server.registry.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Predicate;

import eqloot.server.registry.CharacterState;
import eqloot.server.registry.CharacterType;

/**
 * A {@link CharacterStore} in memory, for domain tests. It checks the same uniqueness rules as
 * the database's indexes (R4, R5, R7) on every save, so a save in the wrong order fails, and
 * it records which characters were loaded for change.
 */
class InMemoryCharacterStore implements CharacterStore {

    private final Map<Long, Member> members = new HashMap<>();
    private final Map<String, Member> membersByUser = new HashMap<>();
    private final Map<Long, RegisteredCharacter> characters = new LinkedHashMap<>();
    private final Set<Long> loadedForChange = new TreeSet<>();
    private long nextId = 1;
    private int saves;

    Member addMember(long serverId, long discordUserId) {
        Member member = new Member(nextId++, serverId);
        members.put(member.id(), member);
        membersByUser.put(serverId + "/" + discordUserId, member);
        return member;
    }

    RegisteredCharacter get(long id) {
        return characters.get(id);
    }

    Set<Long> loadedForChange() {
        return loadedForChange;
    }

    int saves() {
        return saves;
    }

    @Override
    public Optional<Member> findMember(long serverId, long discordUserId) {
        return Optional.ofNullable(membersByUser.get(serverId + "/" + discordUserId));
    }

    @Override
    public Optional<RegisteredCharacter> findForChange(long characterId) {
        Optional<RegisteredCharacter> found = Optional.ofNullable(characters.get(characterId));
        found.ifPresent(c -> loadedForChange.add(c.id()));
        return found;
    }

    @Override
    public List<RegisteredCharacter> findActiveByName(long serverId, String nameKey) {
        return active(c -> c.serverId() == serverId && c.nameKey().equals(nameKey));
    }

    @Override
    public List<RegisteredCharacter> findActiveByNameForChange(long serverId, String nameKey) {
        List<RegisteredCharacter> found = findActiveByName(serverId, nameKey);
        found.forEach(c -> loadedForChange.add(c.id()));
        return found;
    }

    @Override
    public List<RegisteredCharacter> findActivePersonasOf(long characterId) {
        return active(c -> Long.valueOf(characterId).equals(c.personaOfId()));
    }

    @Override
    public List<RegisteredCharacter> findActiveOfMember(long memberId) {
        return active(c -> c.memberId() == memberId);
    }

    @Override
    public RegisteredCharacter save(RegisteredCharacter character) {
        if (!members.containsKey(character.memberId())) {
            throw new IllegalStateException("No member " + character.memberId());
        }
        RegisteredCharacter saved = character.id() == null
                ? new RegisteredCharacter(nextId++, character.serverId(), character.memberId(), character.name(),
                        character.eqClass(), character.race(), character.type(), character.personaOfId(),
                        character.state(), character.removedAt())
                : character;
        if (character.id() != null && !characters.containsKey(character.id())) {
            throw new IllegalStateException("Character " + character.id() + " is not stored");
        }
        Map<Long, RegisteredCharacter> after = new LinkedHashMap<>(characters);
        after.put(saved.id(), saved);
        checkIndexes(after.values());
        characters.put(saved.id(), saved);
        saves++;
        return saved;
    }

    private List<RegisteredCharacter> active(Predicate<RegisteredCharacter> filter) {
        return new ArrayList<>(characters.values().stream().filter(c -> !c.isRemoved()).filter(filter).toList());
    }

    /** The unique indexes of V2__servers_members_characters.sql. */
    private static void checkIndexes(Iterable<RegisteredCharacter> all) {
        Set<String> names = new TreeSet<>();
        Set<Long> mainsOf = new TreeSet<>();
        Set<String> nameClasses = new TreeSet<>();
        for (RegisteredCharacter c : all) {
            if (c.isRemoved()) {
                continue;
            }
            boolean clash = (c.type() != CharacterType.PERSONA && !names.add(c.serverId() + "/" + c.nameKey()))
                    || (c.type() == CharacterType.MAIN && c.state() == CharacterState.ACTIVE
                            && !mainsOf.add(c.memberId()))
                    || !nameClasses.add(c.serverId() + "/" + c.nameKey() + "/" + c.eqClass());
            if (clash) {
                throw new ConcurrentChangeException(new IllegalStateException("Unique index violated by " + c));
            }
        }
    }
}
