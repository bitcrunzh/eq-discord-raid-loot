package eqloot.shared;

import static eqloot.shared.EqClass.BARD;
import static eqloot.shared.EqClass.BEASTLORD;
import static eqloot.shared.EqClass.BERSERKER;
import static eqloot.shared.EqClass.CLERIC;
import static eqloot.shared.EqClass.DRUID;
import static eqloot.shared.EqClass.ENCHANTER;
import static eqloot.shared.EqClass.MAGICIAN;
import static eqloot.shared.EqClass.MONK;
import static eqloot.shared.EqClass.NECROMANCER;
import static eqloot.shared.EqClass.PALADIN;
import static eqloot.shared.EqClass.RANGER;
import static eqloot.shared.EqClass.ROGUE;
import static eqloot.shared.EqClass.SHADOW_KNIGHT;
import static eqloot.shared.EqClass.SHAMAN;
import static eqloot.shared.EqClass.WARRIOR;
import static eqloot.shared.EqClass.WIZARD;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Which race and class combinations are valid in EverQuest (spec 002, R6).
 *
 * <p>The chart follows the live servers as of December 2025 (expansion "Shattering of Ro").
 * Source: the "Available Classes" column of the race chart at
 * <a href="https://everquest.allakhazam.com/wiki/EQ:races">everquest.allakhazam.com/wiki/EQ:races</a>,
 * cross-checked against the official expansion notes for the most recent additions:
 * Dark Elf Ranger (The Outer Brood, 2024,
 * <a href="https://everquest.allakhazam.com/wiki/eq:The_Outer_Brood_Overview">overview</a>) and
 * Vah Shir Druid (Shattering of Ro, 2025,
 * <a href="https://www.daybreakgames.com/press/eq/article/eq-sor-is-live">press release</a>).
 * Each new expansion may add a combination; update this chart when it does.
 */
public final class RaceClassRules {

    private static final Map<EqRace, Set<EqClass>> CHART = new EnumMap<>(EqRace.class);

    static {
        allow(EqRace.HUMAN, WARRIOR, CLERIC, PALADIN, RANGER, SHADOW_KNIGHT, DRUID, MONK, BARD,
                ROGUE, NECROMANCER, WIZARD, MAGICIAN, ENCHANTER);
        allow(EqRace.BARBARIAN, WARRIOR, ROGUE, SHAMAN, BEASTLORD, BERSERKER);
        allow(EqRace.ERUDITE, CLERIC, PALADIN, SHADOW_KNIGHT, NECROMANCER, WIZARD, MAGICIAN,
                ENCHANTER);
        allow(EqRace.WOOD_ELF, WARRIOR, RANGER, DRUID, BARD, ROGUE, BEASTLORD);
        allow(EqRace.HIGH_ELF, CLERIC, PALADIN, WIZARD, MAGICIAN, ENCHANTER);
        allow(EqRace.DARK_ELF, WARRIOR, CLERIC, RANGER, SHADOW_KNIGHT, ROGUE, NECROMANCER, WIZARD,
                MAGICIAN, ENCHANTER);
        allow(EqRace.HALF_ELF, WARRIOR, PALADIN, RANGER, DRUID, BARD, ROGUE);
        allow(EqRace.DWARF, WARRIOR, CLERIC, PALADIN, ROGUE, BERSERKER);
        allow(EqRace.TROLL, WARRIOR, SHADOW_KNIGHT, SHAMAN, BEASTLORD, BERSERKER);
        allow(EqRace.OGRE, WARRIOR, SHADOW_KNIGHT, SHAMAN, BEASTLORD, BERSERKER);
        allow(EqRace.HALFLING, WARRIOR, CLERIC, PALADIN, RANGER, DRUID, ROGUE);
        allow(EqRace.GNOME, WARRIOR, CLERIC, PALADIN, SHADOW_KNIGHT, ROGUE, NECROMANCER, WIZARD,
                MAGICIAN, ENCHANTER);
        allow(EqRace.IKSAR, WARRIOR, SHADOW_KNIGHT, MONK, SHAMAN, NECROMANCER, BEASTLORD);
        allow(EqRace.VAH_SHIR, WARRIOR, DRUID, BARD, ROGUE, SHAMAN, BEASTLORD, BERSERKER);
        allow(EqRace.FROGLOK, WARRIOR, CLERIC, PALADIN, SHADOW_KNIGHT, MONK, ROGUE, SHAMAN,
                NECROMANCER, WIZARD);
        allow(EqRace.DRAKKIN, WARRIOR, CLERIC, PALADIN, RANGER, SHADOW_KNIGHT, DRUID, MONK, BARD,
                ROGUE, NECROMANCER, WIZARD, MAGICIAN, ENCHANTER);

        for (EqRace race : EqRace.values()) {
            if (!CHART.containsKey(race)) {
                throw new IllegalStateException("RaceClassRules has no chart row for " + race);
            }
        }
    }

    private RaceClassRules() {
    }

    private static void allow(EqRace race, EqClass... classes) {
        CHART.put(race, Collections.unmodifiableSet(EnumSet.copyOf(List.of(classes))));
    }

    /** Whether a character of this race may be this class. */
    public static boolean isValid(EqRace race, EqClass eqClass) {
        Objects.requireNonNull(race, "race");
        Objects.requireNonNull(eqClass, "eqClass");
        return CHART.get(race).contains(eqClass);
    }
}
