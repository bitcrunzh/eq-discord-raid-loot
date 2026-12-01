package eqloot.shared;

/** The sixteen playable EverQuest classes on live servers (spec 002, R6). */
public enum EqClass {
    WARRIOR("Warrior"),
    CLERIC("Cleric"),
    PALADIN("Paladin"),
    RANGER("Ranger"),
    SHADOW_KNIGHT("Shadow Knight"),
    DRUID("Druid"),
    MONK("Monk"),
    BARD("Bard"),
    ROGUE("Rogue"),
    SHAMAN("Shaman"),
    NECROMANCER("Necromancer"),
    WIZARD("Wizard"),
    MAGICIAN("Magician"),
    ENCHANTER("Enchanter"),
    BEASTLORD("Beastlord"),
    BERSERKER("Berserker");

    private final String displayName;

    EqClass(String displayName) {
        this.displayName = displayName;
    }

    /** The class name as players see it in game, for example "Shadow Knight". */
    public String displayName() {
        return displayName;
    }
}
