package eqloot.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * The full race/class chart, row by row, as on live servers (see {@link RaceClassRules} for
 * the sources). Every row lists exactly the valid classes; all other classes must be refused.
 */
class RaceClassRulesTest {

    static Stream<Arguments> chart() {
        return Stream.of(
                row(EqRace.HUMAN, "WAR CLR PAL RNG SHD DRU MNK BRD ROG NEC WIZ MAG ENC"),
                row(EqRace.BARBARIAN, "WAR ROG SHM BST BER"),
                row(EqRace.ERUDITE, "CLR PAL SHD NEC WIZ MAG ENC"),
                row(EqRace.WOOD_ELF, "WAR RNG DRU BRD ROG BST"),
                row(EqRace.HIGH_ELF, "CLR PAL WIZ MAG ENC"),
                row(EqRace.DARK_ELF, "WAR CLR RNG SHD ROG NEC WIZ MAG ENC"),
                row(EqRace.HALF_ELF, "WAR PAL RNG DRU BRD ROG"),
                row(EqRace.DWARF, "WAR CLR PAL ROG BER"),
                row(EqRace.TROLL, "WAR SHD SHM BST BER"),
                row(EqRace.OGRE, "WAR SHD SHM BST BER"),
                row(EqRace.HALFLING, "WAR CLR PAL RNG DRU ROG"),
                row(EqRace.GNOME, "WAR CLR PAL SHD ROG NEC WIZ MAG ENC"),
                row(EqRace.IKSAR, "WAR SHD MNK SHM NEC BST"),
                row(EqRace.VAH_SHIR, "WAR DRU BRD ROG SHM BST BER"),
                row(EqRace.FROGLOK, "WAR CLR PAL SHD MNK ROG SHM NEC WIZ"),
                row(EqRace.DRAKKIN, "WAR CLR PAL RNG SHD DRU MNK BRD ROG NEC WIZ MAG ENC"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("chart")
    void rowMatchesTheChart(EqRace race, Set<EqClass> expected) {
        Set<EqClass> actual = Arrays.stream(EqClass.values())
                .filter(eqClass -> RaceClassRules.isValid(race, eqClass))
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(EqClass.class)));

        assertThat(actual).as("valid classes for %s", race).isEqualTo(expected);
    }

    @Test
    void testChartListsEveryRace() {
        assertThat(chart().map(arguments -> arguments.get()[0]))
                .containsExactlyInAnyOrder((Object[]) EqRace.values());
    }

    @Test
    void displayNamesReadAsInGame() {
        assertThat(EqClass.SHADOW_KNIGHT.displayName()).isEqualTo("Shadow Knight");
        assertThat(EqRace.VAH_SHIR.displayName()).isEqualTo("Vah Shir");
        assertThat(EqRace.HALF_ELF.displayName()).isEqualTo("Half Elf");
    }

    @Test
    void nullIsRejected() {
        assertThatNullPointerException().isThrownBy(() -> RaceClassRules.isValid(null, EqClass.WARRIOR));
        assertThatNullPointerException().isThrownBy(() -> RaceClassRules.isValid(EqRace.HUMAN, null));
    }

    private static Arguments row(EqRace race, String classes) {
        Set<EqClass> set = EnumSet.noneOf(EqClass.class);
        for (String abbreviation : List.of(classes.split(" "))) {
            set.add(byAbbreviation(abbreviation));
        }
        return Arguments.of(race, set);
    }

    /** EQ's own three-letter class abbreviations, used only to keep the rows short. */
    private static EqClass byAbbreviation(String abbreviation) {
        return switch (abbreviation) {
            case "WAR" -> EqClass.WARRIOR;
            case "CLR" -> EqClass.CLERIC;
            case "PAL" -> EqClass.PALADIN;
            case "RNG" -> EqClass.RANGER;
            case "SHD" -> EqClass.SHADOW_KNIGHT;
            case "DRU" -> EqClass.DRUID;
            case "MNK" -> EqClass.MONK;
            case "BRD" -> EqClass.BARD;
            case "ROG" -> EqClass.ROGUE;
            case "SHM" -> EqClass.SHAMAN;
            case "NEC" -> EqClass.NECROMANCER;
            case "WIZ" -> EqClass.WIZARD;
            case "MAG" -> EqClass.MAGICIAN;
            case "ENC" -> EqClass.ENCHANTER;
            case "BST" -> EqClass.BEASTLORD;
            case "BER" -> EqClass.BERSERKER;
            default -> throw new IllegalArgumentException("Unknown class abbreviation: " + abbreviation);
        };
    }
}
