package eqloot.shared;

/** The sixteen playable EverQuest races on live servers (spec 002, R6). */
public enum EqRace {
    HUMAN("Human"),
    BARBARIAN("Barbarian"),
    ERUDITE("Erudite"),
    WOOD_ELF("Wood Elf"),
    HIGH_ELF("High Elf"),
    DARK_ELF("Dark Elf"),
    HALF_ELF("Half Elf"),
    DWARF("Dwarf"),
    TROLL("Troll"),
    OGRE("Ogre"),
    HALFLING("Halfling"),
    GNOME("Gnome"),
    IKSAR("Iksar"),
    VAH_SHIR("Vah Shir"),
    FROGLOK("Froglok"),
    DRAKKIN("Drakkin");

    private final String displayName;

    EqRace(String displayName) {
        this.displayName = displayName;
    }

    /** The race name as players see it in game, for example "Vah Shir". */
    public String displayName() {
        return displayName;
    }
}
