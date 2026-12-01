package eqloot.shared.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import eqloot.shared.EqClass;
import eqloot.shared.EqRace;
import eqloot.shared.RaceClassRules;
import java.util.Arrays;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Acceptance tests for spec 002, rule R6 and AC7: race and class must be a valid EQ
 * combination. Only combinations that are certain on the official EverQuest race/class
 * chart are tested here.
 */
class RaceClassRulesAcceptanceTest {

    @Test
    @DisplayName("AC7: Given an invalid race and class (for example an Ogre Wizard), then it is refused")
    void ac7_ogreWizardIsRefused() {
        // Given an Ogre Wizard
        EqRace race = EqRace.OGRE;
        EqClass eqClass = EqClass.WIZARD;

        // When the combination is checked
        boolean valid = RaceClassRules.isValid(race, eqClass);

        // Then it is refused
        assertThat(valid).isFalse();
    }

    static Stream<Arguments> invalidCombinations() {
        return Stream.of(
                Arguments.of(EqRace.OGRE, EqClass.WIZARD),
                Arguments.of(EqRace.OGRE, EqClass.CLERIC),
                Arguments.of(EqRace.TROLL, EqClass.PALADIN),
                Arguments.of(EqRace.TROLL, EqClass.WIZARD),
                Arguments.of(EqRace.HALFLING, EqClass.NECROMANCER),
                Arguments.of(EqRace.BARBARIAN, EqClass.WIZARD),
                Arguments.of(EqRace.DWARF, EqClass.WIZARD),
                Arguments.of(EqRace.IKSAR, EqClass.PALADIN),
                Arguments.of(EqRace.VAH_SHIR, EqClass.WIZARD),
                Arguments.of(EqRace.WOOD_ELF, EqClass.SHADOW_KNIGHT),
                Arguments.of(EqRace.HIGH_ELF, EqClass.ROGUE),
                Arguments.of(EqRace.DARK_ELF, EqClass.PALADIN),
                Arguments.of(EqRace.ERUDITE, EqClass.RANGER));
    }

    @ParameterizedTest(name = "AC7: {0} {1} is refused")
    @MethodSource("invalidCombinations")
    @DisplayName("AC7: Given an invalid race and class, then it is refused")
    void ac7_invalidCombinationIsRefused(EqRace race, EqClass eqClass) {
        // Given an invalid race and class, when checked, then it is refused
        assertThat(RaceClassRules.isValid(race, eqClass))
                .as("%s %s should be refused", race, eqClass)
                .isFalse();
    }

    static Stream<Arguments> validCombinations() {
        return Stream.of(
                Arguments.of(EqRace.HUMAN, EqClass.CLERIC),
                Arguments.of(EqRace.HUMAN, EqClass.MONK),
                Arguments.of(EqRace.GNOME, EqClass.WIZARD),
                Arguments.of(EqRace.IKSAR, EqClass.MONK),
                Arguments.of(EqRace.IKSAR, EqClass.NECROMANCER),
                Arguments.of(EqRace.VAH_SHIR, EqClass.BEASTLORD),
                Arguments.of(EqRace.OGRE, EqClass.SHADOW_KNIGHT),
                Arguments.of(EqRace.TROLL, EqClass.SHAMAN),
                Arguments.of(EqRace.BARBARIAN, EqClass.SHAMAN),
                Arguments.of(EqRace.BARBARIAN, EqClass.ROGUE),
                Arguments.of(EqRace.DARK_ELF, EqClass.NECROMANCER),
                Arguments.of(EqRace.WOOD_ELF, EqClass.RANGER),
                Arguments.of(EqRace.HIGH_ELF, EqClass.PALADIN),
                Arguments.of(EqRace.HIGH_ELF, EqClass.ENCHANTER),
                Arguments.of(EqRace.DWARF, EqClass.CLERIC),
                Arguments.of(EqRace.DWARF, EqClass.BERSERKER),
                Arguments.of(EqRace.HALFLING, EqClass.DRUID),
                Arguments.of(EqRace.ERUDITE, EqClass.WIZARD),
                Arguments.of(EqRace.ERUDITE, EqClass.MAGICIAN),
                Arguments.of(EqRace.HALF_ELF, EqClass.BARD),
                Arguments.of(EqRace.FROGLOK, EqClass.SHAMAN));
    }

    @ParameterizedTest(name = "R6: {0} {1} is accepted")
    @MethodSource("validCombinations")
    @DisplayName("R6: Given a valid race and class, then it is accepted")
    void r6_validCombinationIsAccepted(EqRace race, EqClass eqClass) {
        // Given a valid race and class, when checked, then it is accepted
        assertThat(RaceClassRules.isValid(race, eqClass))
                .as("%s %s should be accepted", race, eqClass)
                .isTrue();
    }

    @ParameterizedTest(name = "R6: {0} has at least one valid class")
    @EnumSource(EqRace.class)
    @DisplayName("R6: Every race has at least one valid class")
    void r6_everyRaceHasAtLeastOneValidClass(EqRace race) {
        boolean anyValid = Arrays.stream(EqClass.values())
                .anyMatch(eqClass -> RaceClassRules.isValid(race, eqClass));

        assertThat(anyValid).as("%s should have at least one valid class", race).isTrue();
    }

    @ParameterizedTest(name = "R6: {0} has at least one valid race")
    @EnumSource(EqClass.class)
    @DisplayName("R6: Every class has at least one valid race")
    void r6_everyClassHasAtLeastOneValidRace(EqClass eqClass) {
        boolean anyValid = Arrays.stream(EqRace.values())
                .anyMatch(race -> RaceClassRules.isValid(race, eqClass));

        assertThat(anyValid).as("%s should have at least one valid race", eqClass).isTrue();
    }

    @Test
    @DisplayName("R6: The races cover every playable race on live servers")
    void r6_racesCoverEveryLiveRace() {
        assertThat(EqRace.values()).containsExactlyInAnyOrder(
                EqRace.HUMAN,
                EqRace.BARBARIAN,
                EqRace.ERUDITE,
                EqRace.WOOD_ELF,
                EqRace.HIGH_ELF,
                EqRace.DARK_ELF,
                EqRace.HALF_ELF,
                EqRace.DWARF,
                EqRace.TROLL,
                EqRace.OGRE,
                EqRace.HALFLING,
                EqRace.GNOME,
                EqRace.IKSAR,
                EqRace.VAH_SHIR,
                EqRace.FROGLOK,
                EqRace.DRAKKIN);
    }

    @Test
    @DisplayName("R6: The classes cover every playable class on live servers")
    void r6_classesCoverEveryLiveClass() {
        assertThat(EqClass.values()).containsExactlyInAnyOrder(
                EqClass.WARRIOR,
                EqClass.CLERIC,
                EqClass.PALADIN,
                EqClass.RANGER,
                EqClass.SHADOW_KNIGHT,
                EqClass.DRUID,
                EqClass.MONK,
                EqClass.BARD,
                EqClass.ROGUE,
                EqClass.SHAMAN,
                EqClass.NECROMANCER,
                EqClass.WIZARD,
                EqClass.MAGICIAN,
                EqClass.ENCHANTER,
                EqClass.BEASTLORD,
                EqClass.BERSERKER);
    }
}
