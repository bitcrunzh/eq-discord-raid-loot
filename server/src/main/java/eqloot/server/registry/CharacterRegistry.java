package eqloot.server.registry;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import eqloot.server.registry.persistence.DiscordServerEntity;
import eqloot.server.registry.persistence.DiscordServerRepository;
import eqloot.server.registry.persistence.EqCharacterEntity;
import eqloot.server.registry.persistence.EqCharacterRepository;
import eqloot.server.registry.persistence.MemberEntity;
import eqloot.server.registry.persistence.MemberRepository;
import eqloot.shared.CharacterName;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;
import eqloot.shared.RaceClassRules;

/**
 * Registers the EQ characters members own (spec 002). Holds every registration rule, so the
 * website and the Discord commands, which both call it, behave the same (R2).
 *
 * <p>Each call runs in one transaction. Rules are checked here so the member gets a clear
 * reason. Two requests that race each other are kept apart in two ways: the character being
 * changed, and the main or alt a persona is added to, are locked for the transaction, so a
 * persona cannot be added to a character that is being renamed or removed (R5); and the
 * database unique indexes catch clashing names and mains. A clash there, or a lock that cannot
 * be taken, is returned as a refusal too.
 *
 * <p>Only the case where approval is not required is handled so far: changes apply at once
 * and characters are {@link CharacterState#ACTIVE} (AC12). The approval flow (R9, R10) is
 * added on top of the {@code apply…} steps.
 */
@Service
public class CharacterRegistry {

    static final String CONTACT_OFFICER =
            "%s is already registered by another member. If it is your character, contact an officer.";
    /** Longest name the database stores (eq_character.name). */
    static final int MAX_NAME_LENGTH = 64;
    static final String CONCURRENT_CHANGE = "Your change clashed with another change made at the same time. "
            + "Check your characters and try again. If a name is registered by another member, contact an officer.";

    private static final Comparator<CharacterView> LIST_ORDER = Comparator
            .comparing(CharacterView::name)
            .thenComparing(CharacterView::type)
            .thenComparingLong(CharacterView::id);

    private final DiscordServerRepository servers;
    private final MemberRepository members;
    private final EqCharacterRepository characters;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public CharacterRegistry(DiscordServerRepository servers, MemberRepository members,
            EqCharacterRepository characters, PlatformTransactionManager transactionManager, Clock clock) {
        this.servers = servers;
        this.members = members;
        this.characters = characters;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /** Adds a main, alt or persona for the member (R3 to R7, R17). */
    public RegistryResult<CharacterView> add(AddCharacter command) {
        Objects.requireNonNull(command, "command");
        return inTransaction(() -> {
            Optional<MemberEntity> member = findMember(command.serverId(), command.discordUserId());
            if (member.isEmpty()) {
                return notAMember();
            }
            Optional<String> invalid = checkValues(command.name(), command.eqClass(), command.race(), command.type());
            if (invalid.isPresent()) {
                return RegistryResult.refused(invalid.get());
            }
            CharacterName name = CharacterName.of(command.name());
            return command.type() == CharacterType.PERSONA
                    ? addPersona(member.get(), name, command.eqClass(), command.race())
                    : addMainOrAlt(member.get(), name, command.eqClass(), command.race(), command.type());
        });
    }

    /** Replaces the name, class, race and type of one of the member's characters (R3 to R7, R17). */
    public RegistryResult<CharacterView> edit(EditCharacter command) {
        Objects.requireNonNull(command, "command");
        return inTransaction(() -> {
            Optional<EqCharacterEntity> found =
                    findOwnCharacter(command.serverId(), command.discordUserId(), command.characterId());
            if (found.isEmpty()) {
                return notYourCharacter();
            }
            Optional<String> invalid = checkValues(command.name(), command.eqClass(), command.race(), command.type());
            if (invalid.isPresent()) {
                return RegistryResult.refused(invalid.get());
            }
            EqCharacterEntity character = found.get();
            CharacterName name = CharacterName.of(command.name());
            return command.type() == CharacterType.PERSONA
                    ? editIntoPersona(character, name, command.eqClass(), command.race())
                    : editIntoMainOrAlt(character, name, command.eqClass(), command.race(), command.type());
        });
    }

    /**
     * Marks one of the member's characters as removed, with its personas. Removed characters
     * are kept, so past awards still show them (R16).
     */
    public RegistryResult<CharacterView> remove(long serverId, long discordUserId, long characterId) {
        return inTransaction(() -> {
            Optional<EqCharacterEntity> found = findOwnCharacter(serverId, discordUserId, characterId);
            if (found.isEmpty()) {
                return notYourCharacter();
            }
            EqCharacterEntity character = found.get();
            var now = clock.instant();
            // A persona needs its main or alt (R5), so it goes with it.
            for (EqCharacterEntity persona : characters.findByPersonaOfIdAndRemovedAtIsNull(character.getId())) {
                persona.setRemovedAt(now);
            }
            character.setRemovedAt(now);
            characters.flush();
            return RegistryResult.success(view(character));
        });
    }

    /** Makes one of the member's mains or alts their main, and the old main an alt (R4). */
    public RegistryResult<CharacterView> makeMain(long serverId, long discordUserId, long characterId) {
        return inTransaction(() -> {
            Optional<EqCharacterEntity> found = findOwnCharacter(serverId, discordUserId, characterId);
            if (found.isEmpty()) {
                return notYourCharacter();
            }
            EqCharacterEntity character = found.get();
            if (character.getType() == CharacterType.PERSONA) {
                return RegistryResult.refused("A persona cannot be your main. Make " + character.getName()
                        + " your main instead.");
            }
            if (character.getType() != CharacterType.MAIN) {
                demoteMain(character.getMember(), character);
                character.setType(CharacterType.MAIN);
                characters.flush();
            }
            return RegistryResult.success(view(character));
        });
    }

    /** The member's characters that are not removed, including personas (R16). */
    public List<CharacterView> list(long serverId, long discordUserId) {
        return transaction.execute(status -> findMember(serverId, discordUserId)
                .map(member -> characters.findByMemberIdAndRemovedAtIsNull(member.getId()).stream()
                        .map(CharacterRegistry::view)
                        .sorted(LIST_ORDER)
                        .toList())
                .orElse(List.of()));
    }

    // ---------------------------------------------------------------- add

    private RegistryResult<CharacterView> addMainOrAlt(MemberEntity member, CharacterName name, EqClass eqClass,
            EqRace race, CharacterType type) {
        Optional<String> taken = checkNameFree(member, name, null);
        if (taken.isPresent()) {
            return RegistryResult.refused(taken.get());
        }
        if (type == CharacterType.MAIN) {
            demoteMain(member, null);
        }
        EqCharacterEntity character = new EqCharacterEntity(member.getServer(), member, name.value(), eqClass, race,
                type);
        character.setState(CharacterState.ACTIVE);
        return RegistryResult.success(view(characters.saveAndFlush(character)));
    }

    private RegistryResult<CharacterView> addPersona(MemberEntity member, CharacterName name, EqClass eqClass,
            EqRace race) {
        Optional<EqCharacterEntity> owner = findOwnMainOrAlt(member, name);
        if (owner.isEmpty()) {
            return noMainOrAltNamed(name);
        }
        Optional<String> clash = checkPersonaClass(owner.get(), eqClass, null);
        if (clash.isPresent()) {
            return RegistryResult.refused(clash.get());
        }
        EqCharacterEntity persona = new EqCharacterEntity(member.getServer(), member, owner.get().getName(), eqClass,
                race, CharacterType.PERSONA);
        persona.setPersonaOf(owner.get());
        persona.setState(CharacterState.ACTIVE);
        return RegistryResult.success(view(characters.saveAndFlush(persona)));
    }

    // ---------------------------------------------------------------- edit

    private RegistryResult<CharacterView> editIntoMainOrAlt(EqCharacterEntity character, CharacterName name,
            EqClass eqClass, EqRace race, CharacterType type) {
        MemberEntity member = character.getMember();
        Optional<String> taken = checkNameFree(member, name, character);
        if (taken.isPresent()) {
            return RegistryResult.refused(taken.get());
        }
        List<EqCharacterEntity> personas = character.getType() == CharacterType.PERSONA
                ? List.of()
                : characters.findByPersonaOfIdAndRemovedAtIsNull(character.getId());
        for (EqCharacterEntity persona : personas) {
            if (persona.getEqClass() == eqClass) {
                return RegistryResult.refused(character.getName() + " has " + withArticle(label(eqClass))
                        + " persona. A persona needs a different class from its character.");
            }
        }
        if (type == CharacterType.MAIN && character.getType() != CharacterType.MAIN) {
            demoteMain(member, character);
        }
        // The personas share the character's name (R5), so a rename renames them too.
        for (EqCharacterEntity persona : personas) {
            persona.setName(name.value());
        }
        character.setName(name.value());
        character.setEqClass(eqClass);
        character.setRace(race);
        character.setType(type);
        character.setPersonaOf(null);
        characters.flush();
        return RegistryResult.success(view(character));
    }

    private RegistryResult<CharacterView> editIntoPersona(EqCharacterEntity character, CharacterName name,
            EqClass eqClass, EqRace race) {
        if (character.getType() != CharacterType.PERSONA
                && !characters.findByPersonaOfIdAndRemovedAtIsNull(character.getId()).isEmpty()) {
            return RegistryResult.refused(character.getName()
                    + " has personas, so it cannot become a persona. Remove its personas first.");
        }
        Optional<EqCharacterEntity> owner = findOwnMainOrAlt(character.getMember(), name);
        if (owner.isEmpty()) {
            return noMainOrAltNamed(name);
        }
        if (owner.get().getId().equals(character.getId())) {
            return RegistryResult.refused("A character cannot be a persona of itself. Give "
                    + character.getName() + " the name of another of your mains or alts.");
        }
        Optional<String> clash = checkPersonaClass(owner.get(), eqClass, character);
        if (clash.isPresent()) {
            return RegistryResult.refused(clash.get());
        }
        character.setName(owner.get().getName());
        character.setEqClass(eqClass);
        character.setRace(race);
        // The type and its persona_of must change together (ck_eq_character_persona_of).
        character.setType(CharacterType.PERSONA);
        character.setPersonaOf(owner.get());
        characters.flush();
        return RegistryResult.success(view(character));
    }

    // ---------------------------------------------------------------- rules

    /** R3, R6: every value is given and the race can be the class. */
    private static Optional<String> checkValues(String name, EqClass eqClass, EqRace race, CharacterType type) {
        if (name == null || name.isBlank()) {
            return Optional.of("Enter the character's name.");
        }
        try {
            CharacterName.of(name);
        } catch (IllegalArgumentException e) {
            return Optional.of("A character name may contain letters only.");
        }
        if (name.strip().length() > MAX_NAME_LENGTH) {
            return Optional.of("A character name may be at most " + MAX_NAME_LENGTH + " letters long.");
        }
        if (eqClass == null) {
            return Optional.of("Choose the character's class.");
        }
        if (race == null) {
            return Optional.of("Choose the character's race.");
        }
        if (type == null) {
            return Optional.of("Choose whether the character is a main, an alt or a persona.");
        }
        if (!RaceClassRules.isValid(race, eqClass)) {
            return Optional.of(capitalise(withArticle(label(race))) + " cannot be " + withArticle(label(eqClass))
                    + " in EverQuest.");
        }
        return Optional.empty();
    }

    /**
     * R7: no other main or alt in the server has the name. {@code self} is the character being
     * edited, which may keep its own name.
     */
    private Optional<String> checkNameFree(MemberEntity member, CharacterName name, EqCharacterEntity self) {
        for (EqCharacterEntity other : nonPersonasNamed(member.getServer(), name)) {
            if (self != null && other.getId().equals(self.getId())) {
                continue;
            }
            if (!other.getMember().getId().equals(member.getId())) {
                return Optional.of(CONTACT_OFFICER.formatted(name.value()));
            }
            return Optional.of("You already have a character named " + name.value()
                    + ". To play it as another class, add a persona.");
        }
        return Optional.empty();
    }

    /**
     * R5: a persona's class differs from its character's and from the character's other
     * personas. {@code self} is the persona being edited, if any.
     */
    private Optional<String> checkPersonaClass(EqCharacterEntity owner, EqClass eqClass, EqCharacterEntity self) {
        if (owner.getEqClass() == eqClass) {
            return Optional.of(owner.getName() + " is already " + withArticle(label(eqClass))
                    + ". A persona needs a different class.");
        }
        for (EqCharacterEntity persona : characters.findByPersonaOfIdAndRemovedAtIsNull(owner.getId())) {
            if (self != null && persona.getId().equals(self.getId())) {
                continue;
            }
            if (persona.getEqClass() == eqClass) {
                return Optional.of(owner.getName() + " already has " + withArticle(label(eqClass)) + " persona.");
            }
        }
        return Optional.empty();
    }

    /** R4: turns the member's main, if any and other than {@code keep}, into an alt. */
    private void demoteMain(MemberEntity member, EqCharacterEntity keep) {
        boolean demoted = false;
        for (EqCharacterEntity main : characters.findByMemberIdAndTypeAndRemovedAtIsNull(member.getId(),
                CharacterType.MAIN)) {
            if (keep != null && main.getId().equals(keep.getId())) {
                continue;
            }
            main.setType(CharacterType.ALT);
            demoted = true;
        }
        if (demoted) {
            // Write the demotion before the new main, so the one-main index never sees two.
            characters.flush();
        }
    }

    // ---------------------------------------------------------------- lookups

    private Optional<MemberEntity> findMember(long serverId, long discordUserId) {
        return members.findByServerIdAndDiscordUserId(serverId, discordUserId);
    }

    /**
     * A character that is not removed, in the server, and owned by the member. It is locked for
     * the transaction, so no persona is added to it while it is changed or removed (R5).
     */
    private Optional<EqCharacterEntity> findOwnCharacter(long serverId, long discordUserId, long characterId) {
        return findMember(serverId, discordUserId).flatMap(member -> characters.findByIdForUpdate(characterId)
                .filter(c -> !c.isRemoved())
                .filter(c -> c.getServer().getId() == serverId)
                .filter(c -> c.getMember().getId().equals(member.getId())));
    }

    /**
     * R5: the member's own main or alt with this name, which a persona belongs to. It is locked
     * for the transaction, so it cannot be renamed or removed while the persona is saved.
     */
    private Optional<EqCharacterEntity> findOwnMainOrAlt(MemberEntity member, CharacterName name) {
        return characters.findForUpdateByServerIdAndNameKeyAndRemovedAtIsNull(member.getServer().getId(), key(name))
                .stream()
                .filter(c -> c.getType() != CharacterType.PERSONA)
                .filter(c -> c.getMember().getId().equals(member.getId()))
                .findFirst();
    }

    private List<EqCharacterEntity> nonPersonasNamed(DiscordServerEntity server, CharacterName name) {
        return characters.findByServerIdAndNameKeyAndRemovedAtIsNull(server.getId(), key(name)).stream()
                .filter(c -> c.getType() != CharacterType.PERSONA)
                .toList();
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Runs one registry call in a transaction. A unique index violation, or a lock that cannot
     * be taken (for example a deadlock), means another request changed the same characters at
     * the same time; the member gets a refusal, not an error.
     */
    private RegistryResult<CharacterView> inTransaction(Supplier<RegistryResult<CharacterView>> work) {
        try {
            return transaction.execute(status -> {
                RegistryResult<CharacterView> result = work.get();
                if (result instanceof RegistryResult.Refused<CharacterView>) {
                    status.setRollbackOnly();
                }
                return result;
            });
        } catch (DataIntegrityViolationException | ConcurrencyFailureException e) {
            return RegistryResult.refused(CONCURRENT_CHANGE);
        }
    }

    private static RegistryResult<CharacterView> notAMember() {
        return RegistryResult.refused("You are not a member of this Discord server's guild yet.");
    }

    private static RegistryResult<CharacterView> notYourCharacter() {
        return RegistryResult.refused("That character is not one of your characters.");
    }

    private static RegistryResult<CharacterView> noMainOrAltNamed(CharacterName name) {
        return RegistryResult.refused("You have no main or alt named " + name.value()
                + ". A persona needs one of your own characters' names. Add " + name.value() + " first.");
    }

    private static String key(CharacterName name) {
        return name.value().toLowerCase(Locale.ROOT);
    }

    private static String label(Enum<?> value) {
        String words = value.name().replace('_', ' ').toLowerCase(Locale.ROOT);
        StringBuilder label = new StringBuilder(words.length());
        boolean upper = true;
        for (char c : words.toCharArray()) {
            label.append(upper ? Character.toUpperCase(c) : c);
            upper = c == ' ';
        }
        return label.toString();
    }

    private static String withArticle(String label) {
        return ("AEIOU".indexOf(label.charAt(0)) >= 0 ? "an " : "a ") + label;
    }

    private static String capitalise(String text) {
        return Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    static CharacterView view(EqCharacterEntity character) {
        EqCharacterEntity personaOf = character.getPersonaOf();
        return new CharacterView(character.getId(), character.getName(), character.getEqClass(), character.getRace(),
                character.getType(), personaOf == null ? null : personaOf.getId(), character.getState());
    }
}
