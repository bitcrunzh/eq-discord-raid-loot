package eqloot.shared;

import java.util.Locale;
import java.util.Objects;

/**
 * An EverQuest character name.
 *
 * <p>Names are stored with EQ capitalisation (first letter upper case, the rest lower case)
 * and compared case-insensitively (spec 002). Because the value is always normalised,
 * {@link #equals(Object)} is case-insensitive with respect to the original input.
 */
public record CharacterName(String value) {

    public CharacterName {
        Objects.requireNonNull(value, "value");
        String trimmed = value.strip();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("Character name must not be blank");
        }
        if (!trimmed.chars().allMatch(Character::isLetter)) {
            throw new IllegalArgumentException("Character name may contain letters only: " + value);
        }
        value = trimmed.substring(0, 1).toUpperCase(Locale.ROOT)
                + trimmed.substring(1).toLowerCase(Locale.ROOT);
    }

    public static CharacterName of(String value) {
        return new CharacterName(value);
    }

    @Override
    public String toString() {
        return value;
    }
}
