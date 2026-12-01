package eqloot.server.registry.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import eqloot.server.registry.AddCharacter;
import eqloot.server.registry.CharacterState;
import eqloot.server.registry.CharacterType;
import eqloot.server.registry.EditCharacter;
import eqloot.server.registry.RegistryResult;
import eqloot.shared.EqClass;
import eqloot.shared.EqRace;

/** The registration rules (spec 002, R3 to R7, R16, R17), without Spring or a database. */
class CharacterRegistrationTest {

    static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");
    static final long SERVER = 10;
    static final long USER = 20;
    static final long OTHER_USER = 21;

    private InMemoryCharacterStore store;
    private CharacterRegistration registration;

    @BeforeEach
    void setUp() {
        store = new InMemoryCharacterStore();
        store.addMember(SERVER, USER);
        store.addMember(SERVER, OTHER_USER);
        registration = new CharacterRegistration(store, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    // ---------------------------------------------------------------- values (R3, R6, R17)

    @Test
    void nameIsStoredWithEqCapitalisation() {
        RegisteredCharacter aryn = added(USER, "  aRYN ", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        assertThat(aryn.name()).isEqualTo("Aryn");
        assertThat(aryn.state()).isEqualTo(CharacterState.ACTIVE);
        assertThat(aryn.personaOfId()).isNull();
    }

    @Test
    void missingAndInvalidValuesAreRefusedWithTheirOwnReason() {
        assertThat(refusedAdd("", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN))
                .isEqualTo("Enter the character's name.");
        assertThat(refusedAdd("Ar yn1", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN)).contains("letters only");
        assertThat(refusedAdd("Aryn", null, EqRace.HUMAN, CharacterType.MAIN))
                .isEqualTo("Choose the character's class.");
        assertThat(refusedAdd("Aryn", EqClass.CLERIC, null, CharacterType.MAIN))
                .isEqualTo("Choose the character's race.");
        assertThat(refusedAdd("Aryn", EqClass.CLERIC, EqRace.HUMAN, null))
                .isEqualTo("Choose whether the character is a main, an alt or a persona.");
        assertThat(refusedAdd("Aryn", EqClass.WIZARD, EqRace.OGRE, CharacterType.MAIN))
                .isEqualTo("An Ogre cannot be a Wizard in EverQuest.");
        assertThat(store.saves()).isZero();
    }

    @Test
    void nameLengthIsCheckedOnTheNormalisedName() {
        String longest = "A" + "b".repeat(CharacterRegistration.MAX_NAME_LENGTH - 1);

        assertThat(refusedAdd(longest + "b", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN))
                .isEqualTo("A character name may be at most 64 letters long.");
        // Surrounding spaces are not part of the name.
        assertThat(added(USER, "  " + longest + "  ", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN).name())
                .hasSize(CharacterRegistration.MAX_NAME_LENGTH);
    }

    @Test
    void nameWhoseLowerCaseKeyIsTooLongIsRefused() {
        // Upper-case dotted I lower-cases to two chars, so the key is one longer than the name.
        String name = "İ" + "a".repeat(CharacterRegistration.MAX_NAME_LENGTH - 1);

        assertThat(refusedAdd(name, EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN))
                .isEqualTo("A character name may be at most 64 letters long.");
    }

    @Test
    void unknownMemberIsRefused() {
        assertThat(refused(registration.add(new AddCharacter(SERVER, 99, "Aryn", EqClass.CLERIC, EqRace.HUMAN,
                CharacterType.MAIN)))).isEqualTo("You are not a member of this Discord server's guild yet.");
        assertThat(registration.list(SERVER, 99)).isEmpty();
    }

    // ---------------------------------------------------------------- R4

    @Test
    void newMainDemotesTheOldMain() {
        RegisteredCharacter aryn = added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter bolt = added(USER, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN);

        assertThat(store.get(aryn.id()).type()).isEqualTo(CharacterType.ALT);
        assertThat(store.get(bolt.id()).type()).isEqualTo(CharacterType.MAIN);
    }

    @Test
    void makeMainSwapsMainAndAlt() {
        RegisteredCharacter aryn = added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter bolt = added(USER, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);

        assertThat(success(registration.makeMain(SERVER, USER, bolt.id())).type()).isEqualTo(CharacterType.MAIN);
        assertThat(store.get(aryn.id()).type()).isEqualTo(CharacterType.ALT);
        assertThat(success(registration.makeMain(SERVER, USER, bolt.id())).type()).isEqualTo(CharacterType.MAIN);
    }

    @Test
    void personaCannotBeMadeMain() {
        added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.ALT);
        RegisteredCharacter persona = added(USER, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        assertThat(refused(registration.makeMain(SERVER, USER, persona.id())))
                .isEqualTo("A persona cannot be your main. Make Aryn your main instead.");
        assertThat(store.get(persona.id()).type()).isEqualTo(CharacterType.PERSONA);
    }

    @Test
    void editingAnAltIntoMainDemotesTheOldMain() {
        RegisteredCharacter aryn = added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter bolt = added(USER, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);

        success(registration.edit(edit(bolt, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.MAIN)));

        assertThat(store.get(aryn.id()).type()).isEqualTo(CharacterType.ALT);
        assertThat(store.get(bolt.id()).type()).isEqualTo(CharacterType.MAIN);
    }

    // ---------------------------------------------------------------- R7

    @Test
    void nameOfAnotherMemberIsRefusedWithContactAnOfficer() {
        added(OTHER_USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        assertThat(refusedAdd("ARYN", EqClass.WIZARD, EqRace.GNOME, CharacterType.ALT))
                .isEqualTo("Aryn is already registered by another member. If it is your character, contact an officer.");
        assertThat(refusedAdd("Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA))
                .startsWith("You have no main or alt named Aryn.");
    }

    @Test
    void ownNameTwiceIsRefusedWithAPersonaHint() {
        added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        assertThat(refusedAdd("aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.ALT))
                .isEqualTo("You already have a character named Aryn. To play it as another class, add a persona.");
    }

    @Test
    void characterMayKeepItsOwnNameWhenEdited() {
        RegisteredCharacter aryn = added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        RegisteredCharacter edited = success(registration.edit(edit(aryn, "aryn", EqClass.PALADIN, EqRace.HUMAN,
                CharacterType.MAIN)));

        assertThat(edited.eqClass()).isEqualTo(EqClass.PALADIN);
    }

    // ---------------------------------------------------------------- R5

    @Test
    void personaTakesItsCharactersNameAndLocksIt() {
        RegisteredCharacter aryn = added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        RegisteredCharacter persona = added(USER, "aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        assertThat(persona.name()).isEqualTo("Aryn");
        assertThat(persona.race()).isEqualTo(EqRace.GNOME);
        assertThat(persona.personaOfId()).isEqualTo(aryn.id());
        assertThat(store.loadedForChange()).contains(aryn.id());
    }

    @Test
    void personaNeedsADifferentClassFromItsCharacterAndItsOtherPersonas() {
        added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        added(USER, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        assertThat(refusedAdd("Aryn", EqClass.CLERIC, EqRace.DWARF, CharacterType.PERSONA))
                .isEqualTo("Aryn is already a Cleric. A persona needs a different class.");
        assertThat(refusedAdd("Aryn", EqClass.WIZARD, EqRace.HUMAN, CharacterType.PERSONA))
                .isEqualTo("Aryn already has a Wizard persona.");
    }

    @Test
    void personaMayKeepItsClassWhenEdited() {
        added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter persona = added(USER, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        RegisteredCharacter edited = success(registration.edit(edit(persona, "Aryn", EqClass.WIZARD, EqRace.HUMAN,
                CharacterType.PERSONA)));

        assertThat(edited.race()).isEqualTo(EqRace.HUMAN);
    }

    @Test
    void renamingACharacterRenamesItsPersonas() {
        RegisteredCharacter aryn = added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter persona = added(USER, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        success(registration.edit(edit(aryn, "arynn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN)));

        assertThat(store.get(aryn.id()).name()).isEqualTo("Arynn");
        assertThat(store.get(persona.id()).name()).isEqualTo("Arynn");
    }

    @Test
    void characterCannotTakeTheClassOfItsPersona() {
        RegisteredCharacter aryn = added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        added(USER, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        assertThat(refused(registration.edit(edit(aryn, "Aryn", EqClass.WIZARD, EqRace.HUMAN, CharacterType.MAIN))))
                .isEqualTo("Aryn has a Wizard persona. A persona needs a different class from its character.");
        assertThat(store.get(aryn.id()).eqClass()).isEqualTo(EqClass.CLERIC);
    }

    @Test
    void characterWithPersonasCannotBecomeAPersona() {
        added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter bolt = added(USER, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        added(USER, "Bolt", EqClass.SHAMAN, EqRace.TROLL, CharacterType.PERSONA);

        assertThat(refused(registration.edit(edit(bolt, "Aryn", EqClass.WARRIOR, EqRace.OGRE,
                CharacterType.PERSONA)))).startsWith("Bolt has personas, so it cannot become a persona.");
        assertThat(store.get(bolt.id()).type()).isEqualTo(CharacterType.ALT);
    }

    @Test
    void characterCannotBeEditedIntoAPersonaOfItself() {
        RegisteredCharacter aryn = added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        assertThat(refused(registration.edit(edit(aryn, "Aryn", EqClass.WIZARD, EqRace.HUMAN,
                CharacterType.PERSONA)))).startsWith("A character cannot be a persona of itself.");
        assertThat(store.get(aryn.id()).type()).isEqualTo(CharacterType.MAIN);
    }

    @Test
    void altCanBecomeAPersonaOfAnotherCharacterAndBack() {
        RegisteredCharacter aryn = added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter bolt = added(USER, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);

        RegisteredCharacter persona = success(registration.edit(edit(bolt, "Aryn", EqClass.WARRIOR, EqRace.OGRE,
                CharacterType.PERSONA)));
        assertThat(persona.name()).isEqualTo("Aryn");
        assertThat(persona.personaOfId()).isEqualTo(aryn.id());

        RegisteredCharacter alt = success(registration.edit(edit(bolt, "Bolt", EqClass.WARRIOR, EqRace.OGRE,
                CharacterType.ALT)));
        assertThat(alt.type()).isEqualTo(CharacterType.ALT);
        assertThat(alt.personaOfId()).isNull();
    }

    // ---------------------------------------------------------------- ownership, R16

    @Test
    void anotherMembersCharacterCannotBeChanged() {
        RegisteredCharacter theirs = added(OTHER_USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);

        String reason = "That character is not one of your characters.";
        assertThat(refused(registration.edit(edit(theirs, "Aryn", EqClass.PALADIN, EqRace.HUMAN,
                CharacterType.MAIN)))).isEqualTo(reason);
        assertThat(refused(registration.remove(SERVER, USER, theirs.id()))).isEqualTo(reason);
        assertThat(refused(registration.makeMain(SERVER, USER, theirs.id()))).isEqualTo(reason);
        assertThat(refused(registration.remove(SERVER + 1, OTHER_USER, theirs.id()))).isEqualTo(reason);
        assertThat(store.get(theirs.id())).isEqualTo(theirs);
    }

    @Test
    void removingACharacterRemovesItsPersonasAtTheClockTime() {
        RegisteredCharacter aryn = added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        RegisteredCharacter persona = added(USER, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);

        assertThat(success(registration.remove(SERVER, USER, aryn.id())).removedAt()).isEqualTo(NOW);

        assertThat(store.get(persona.id()).removedAt()).isEqualTo(NOW);
        assertThat(registration.list(SERVER, USER)).isEmpty();
        assertThat(refused(registration.remove(SERVER, USER, aryn.id())))
                .isEqualTo("That character is not one of your characters.");
    }

    @Test
    void removedNameCanBeRegisteredAgain() {
        RegisteredCharacter aryn = added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN);
        success(registration.remove(SERVER, USER, aryn.id()));

        assertThat(added(OTHER_USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.MAIN).id())
                .isNotEqualTo(aryn.id());
    }

    @Test
    void listIsOrderedByNameThenType() {
        added(USER, "Bolt", EqClass.WARRIOR, EqRace.OGRE, CharacterType.ALT);
        added(USER, "Aryn", EqClass.CLERIC, EqRace.HUMAN, CharacterType.ALT);
        added(USER, "Aryn", EqClass.WIZARD, EqRace.GNOME, CharacterType.PERSONA);
        added(USER, "Cael", EqClass.ROGUE, EqRace.HUMAN, CharacterType.MAIN);
        added(OTHER_USER, "Dorn", EqClass.ROGUE, EqRace.HUMAN, CharacterType.MAIN);

        assertThat(registration.list(SERVER, USER))
                .extracting(c -> c.name() + " " + c.type())
                .containsExactly("Aryn ALT", "Aryn PERSONA", "Bolt ALT", "Cael MAIN");
    }

    // ---------------------------------------------------------------- helpers

    private RegisteredCharacter added(long user, String name, EqClass eqClass, EqRace race, CharacterType type) {
        return success(registration.add(new AddCharacter(SERVER, user, name, eqClass, race, type)));
    }

    private String refusedAdd(String name, EqClass eqClass, EqRace race, CharacterType type) {
        int saves = store.saves();
        String reason = refused(registration.add(new AddCharacter(SERVER, USER, name, eqClass, race, type)));
        assertThat(store.saves()).as("a refusal saves nothing").isEqualTo(saves);
        return reason;
    }

    private static EditCharacter edit(RegisteredCharacter character, String name, EqClass eqClass, EqRace race,
            CharacterType type) {
        return new EditCharacter(SERVER, USER, character.id(), name, eqClass, race, type);
    }

    private static <T> T success(RegistryResult<T> result) {
        assertThat(result).isInstanceOf(RegistryResult.Success.class);
        return ((RegistryResult.Success<T>) result).value();
    }

    private static String refused(RegistryResult<?> result) {
        assertThat(result).isInstanceOf(RegistryResult.Refused.class);
        return ((RegistryResult.Refused<?>) result).reason();
    }
}
