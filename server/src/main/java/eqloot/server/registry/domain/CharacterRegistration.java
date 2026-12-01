package eqloot.server.registry.domain;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import eqloot.server.registry.AddCharacter;
import eqloot.server.registry.CharacterState;
import eqloot.server.registry.CharacterType;
import eqloot.server.registry.EditCharacter;
import eqloot.server.registry.RegistryResult;
import eqloot.shared.CharacterName;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;
import eqloot.shared.RaceClassRules;

/**
 * The character registration rules (spec 002, R3 to R7, R16, R17), in plain Java. Storage is
 * reached through a {@link CharacterStore}; each call is expected to run in one unit of work
 * that the caller opens and ends.
 *
 * <p>Every rule is checked before anything is saved, so a refusal changes nothing. Only the
 * case where approval is not required is handled so far: changes apply at once and characters
 * are {@link CharacterState#ACTIVE} (AC12). The approval flow (R9, R10) is added on top.
 */
public class CharacterRegistration {

    /** Longest name the registry stores (R17). */
    public static final int MAX_NAME_LENGTH = 64;

    static final String CONTACT_OFFICER =
            "%s is already registered by another member. If it is your character, contact an officer.";

    private static final Comparator<RegisteredCharacter> LIST_ORDER = Comparator
            .comparing(RegisteredCharacter::name)
            .thenComparing(RegisteredCharacter::type)
            .thenComparing(RegisteredCharacter::id);

    private final CharacterStore store;
    private final Clock clock;

    public CharacterRegistration(CharacterStore store, Clock clock) {
        this.store = Objects.requireNonNull(store, "store");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Adds a main, alt or persona for the member (R3 to R7, R17). */
    public RegistryResult<RegisteredCharacter> add(AddCharacter command) {
        Objects.requireNonNull(command, "command");
        Optional<Member> member = store.findMember(command.serverId(), command.discordUserId());
        if (member.isEmpty()) {
            return RegistryResult.refused("You are not a member of this Discord server's guild yet.");
        }
        Optional<String> invalid = checkValues(command.name(), command.eqClass(), command.race(), command.type());
        if (invalid.isPresent()) {
            return RegistryResult.refused(invalid.get());
        }
        CharacterName name = CharacterName.of(command.name());
        return command.type() == CharacterType.PERSONA
                ? addPersona(member.get(), name, command.eqClass(), command.race())
                : addMainOrAlt(member.get(), name, command.eqClass(), command.race(), command.type());
    }

    /** Replaces the name, class, race and type of one of the member's characters (R3 to R7, R17). */
    public RegistryResult<RegisteredCharacter> edit(EditCharacter command) {
        Objects.requireNonNull(command, "command");
        Optional<RegisteredCharacter> found =
                findOwnCharacter(command.serverId(), command.discordUserId(), command.characterId());
        if (found.isEmpty()) {
            return notYourCharacter();
        }
        Optional<String> invalid = checkValues(command.name(), command.eqClass(), command.race(), command.type());
        if (invalid.isPresent()) {
            return RegistryResult.refused(invalid.get());
        }
        RegisteredCharacter character = found.get();
        CharacterName name = CharacterName.of(command.name());
        return command.type() == CharacterType.PERSONA
                ? editIntoPersona(character, name, command.eqClass(), command.race())
                : editIntoMainOrAlt(character, name, command.eqClass(), command.race(), command.type());
    }

    /**
     * Marks one of the member's characters as removed, with its personas. Removed characters
     * are kept, so past awards still show them (R16).
     */
    public RegistryResult<RegisteredCharacter> remove(long serverId, long discordUserId, long characterId) {
        Optional<RegisteredCharacter> found = findOwnCharacter(serverId, discordUserId, characterId);
        if (found.isEmpty()) {
            return notYourCharacter();
        }
        RegisteredCharacter character = found.get();
        Instant now = clock.instant();
        // A persona needs its main or alt (R5), so it goes with it.
        for (RegisteredCharacter persona : store.findActivePersonasOf(character.id())) {
            store.save(persona.removed(now));
        }
        return RegistryResult.success(store.save(character.removed(now)));
    }

    /** Makes one of the member's mains or alts their main, and the old main an alt (R4). */
    public RegistryResult<RegisteredCharacter> makeMain(long serverId, long discordUserId, long characterId) {
        Optional<RegisteredCharacter> found = findOwnCharacter(serverId, discordUserId, characterId);
        if (found.isEmpty()) {
            return notYourCharacter();
        }
        RegisteredCharacter character = found.get();
        if (character.isPersona()) {
            return RegistryResult.refused("A persona cannot be your main. Make " + character.name()
                    + " your main instead.");
        }
        if (character.type() == CharacterType.MAIN) {
            return RegistryResult.success(character);
        }
        demoteMain(character.memberId(), character);
        return RegistryResult.success(store.save(character.withType(CharacterType.MAIN)));
    }

    /** The member's characters that are not removed, including personas, in list order (R16). */
    public List<RegisteredCharacter> list(long serverId, long discordUserId) {
        return store.findMember(serverId, discordUserId)
                .map(member -> store.findActiveOfMember(member.id()).stream()
                        .sorted(LIST_ORDER)
                        .toList())
                .orElse(List.of());
    }

    // ---------------------------------------------------------------- add

    private RegistryResult<RegisteredCharacter> addMainOrAlt(Member member, CharacterName name, EqClass eqClass,
            EqRace race, CharacterType type) {
        Optional<String> taken = checkNameFree(member, name, null);
        if (taken.isPresent()) {
            return RegistryResult.refused(taken.get());
        }
        if (type == CharacterType.MAIN) {
            demoteMain(member.id(), null);
        }
        return RegistryResult.success(store.save(RegisteredCharacter.newMainOrAlt(member, name.value(), eqClass,
                race, type, CharacterState.ACTIVE)));
    }

    private RegistryResult<RegisteredCharacter> addPersona(Member member, CharacterName name, EqClass eqClass,
            EqRace race) {
        Optional<RegisteredCharacter> owner = findOwnMainOrAlt(member, name);
        if (owner.isEmpty()) {
            return noMainOrAltNamed(name);
        }
        Optional<String> clash = checkPersonaClass(owner.get(), eqClass, null);
        if (clash.isPresent()) {
            return RegistryResult.refused(clash.get());
        }
        return RegistryResult.success(store.save(RegisteredCharacter.newPersona(owner.get(), eqClass, race,
                CharacterState.ACTIVE)));
    }

    // ---------------------------------------------------------------- edit

    private RegistryResult<RegisteredCharacter> editIntoMainOrAlt(RegisteredCharacter character, CharacterName name,
            EqClass eqClass, EqRace race, CharacterType type) {
        Member member = new Member(character.memberId(), character.serverId());
        Optional<String> taken = checkNameFree(member, name, character);
        if (taken.isPresent()) {
            return RegistryResult.refused(taken.get());
        }
        List<RegisteredCharacter> personas = character.isPersona()
                ? List.of()
                : store.findActivePersonasOf(character.id());
        for (RegisteredCharacter persona : personas) {
            if (persona.eqClass() == eqClass) {
                return RegistryResult.refused(character.name() + " has " + withArticle(label(eqClass))
                        + " persona. A persona needs a different class from its character.");
            }
        }
        if (type == CharacterType.MAIN && character.type() != CharacterType.MAIN) {
            demoteMain(member.id(), character);
        }
        // The personas share the character's name (R5), so a rename renames them too.
        for (RegisteredCharacter persona : personas) {
            if (!persona.name().equals(name.value())) {
                store.save(persona.withName(name.value()));
            }
        }
        return RegistryResult.success(store.save(character.edited(name.value(), eqClass, race, type, null)));
    }

    private RegistryResult<RegisteredCharacter> editIntoPersona(RegisteredCharacter character, CharacterName name,
            EqClass eqClass, EqRace race) {
        if (!character.isPersona() && !store.findActivePersonasOf(character.id()).isEmpty()) {
            return RegistryResult.refused(character.name()
                    + " has personas, so it cannot become a persona. Remove its personas first.");
        }
        Optional<RegisteredCharacter> owner = findOwnMainOrAlt(
                new Member(character.memberId(), character.serverId()), name);
        if (owner.isEmpty()) {
            return noMainOrAltNamed(name);
        }
        if (owner.get().sameAs(character)) {
            return RegistryResult.refused("A character cannot be a persona of itself. Give "
                    + character.name() + " the name of another of your mains or alts.");
        }
        Optional<String> clash = checkPersonaClass(owner.get(), eqClass, character);
        if (clash.isPresent()) {
            return RegistryResult.refused(clash.get());
        }
        return RegistryResult.success(store.save(character.edited(owner.get().name(), eqClass, race,
                CharacterType.PERSONA, owner.get().id())));
    }

    // ---------------------------------------------------------------- rules

    /** R3, R6, R17: every value is given, the name is valid and the race can be the class. */
    static Optional<String> checkValues(String name, EqClass eqClass, EqRace race, CharacterType type) {
        if (name == null || name.isBlank()) {
            return Optional.of("Enter the character's name.");
        }
        CharacterName normalised;
        try {
            normalised = CharacterName.of(name);
        } catch (IllegalArgumentException e) {
            return Optional.of("A character name may contain letters only.");
        }
        // Both the name and its lower-case key are stored, so both must fit.
        if (normalised.value().length() > MAX_NAME_LENGTH
                || RegisteredCharacter.key(normalised.value()).length() > MAX_NAME_LENGTH) {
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
    private Optional<String> checkNameFree(Member member, CharacterName name, RegisteredCharacter self) {
        for (RegisteredCharacter other : store.findActiveByName(member.serverId(), key(name))) {
            if (other.isPersona() || other.sameAs(self)) {
                continue;
            }
            if (other.memberId() != member.id()) {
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
    private Optional<String> checkPersonaClass(RegisteredCharacter owner, EqClass eqClass, RegisteredCharacter self) {
        if (owner.eqClass() == eqClass) {
            return Optional.of(owner.name() + " is already " + withArticle(label(eqClass))
                    + ". A persona needs a different class.");
        }
        for (RegisteredCharacter persona : store.findActivePersonasOf(owner.id())) {
            if (persona.sameAs(self)) {
                continue;
            }
            if (persona.eqClass() == eqClass) {
                return Optional.of(owner.name() + " already has " + withArticle(label(eqClass)) + " persona.");
            }
        }
        return Optional.empty();
    }

    /**
     * R4: turns the member's main, if any and other than {@code keep}, into an alt. The
     * demotion is saved before the new main, so there is never more than one.
     */
    private void demoteMain(long memberId, RegisteredCharacter keep) {
        for (RegisteredCharacter main : store.findActiveOfMember(memberId)) {
            if (main.type() == CharacterType.MAIN && !main.sameAs(keep)) {
                store.save(main.withType(CharacterType.ALT));
            }
        }
    }

    // ---------------------------------------------------------------- lookups

    /**
     * A character that is not removed, in the server, and owned by the member. It is loaded for
     * change, so no persona is added to it while it is changed or removed (R5).
     */
    private Optional<RegisteredCharacter> findOwnCharacter(long serverId, long discordUserId, long characterId) {
        return store.findMember(serverId, discordUserId).flatMap(member -> store.findForChange(characterId)
                .filter(c -> !c.isRemoved())
                .filter(c -> c.serverId() == serverId)
                .filter(c -> c.memberId() == member.id()));
    }

    /**
     * R5: the member's own main or alt with this name, which a persona belongs to. It is loaded
     * for change, so it cannot be renamed or removed while the persona is saved.
     */
    private Optional<RegisteredCharacter> findOwnMainOrAlt(Member member, CharacterName name) {
        return store.findActiveByNameForChange(member.serverId(), key(name)).stream()
                .filter(c -> !c.isPersona())
                .filter(c -> c.memberId() == member.id())
                .findFirst();
    }

    // ---------------------------------------------------------------- wording

    private static RegistryResult<RegisteredCharacter> notYourCharacter() {
        return RegistryResult.refused("That character is not one of your characters.");
    }

    private static RegistryResult<RegisteredCharacter> noMainOrAltNamed(CharacterName name) {
        return RegistryResult.refused("You have no main or alt named " + name.value()
                + ". A persona needs one of your own characters' names. Add " + name.value() + " first.");
    }

    private static String key(CharacterName name) {
        return RegisteredCharacter.key(name.value());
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
}
