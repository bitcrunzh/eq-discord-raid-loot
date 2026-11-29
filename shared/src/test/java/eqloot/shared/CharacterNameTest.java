package eqloot.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class CharacterNameTest {

    @Test
    void normalisesToEqCapitalisation() {
        assertThat(CharacterName.of("aRYN").value()).isEqualTo("Aryn");
        assertThat(CharacterName.of("  bolt ").value()).isEqualTo("Bolt");
    }

    @Test
    void comparesCaseInsensitively() {
        assertThat(CharacterName.of("aryn")).isEqualTo(CharacterName.of("ARYN"));
    }

    @Test
    void rejectsBlankNames() {
        assertThatThrownBy(() -> CharacterName.of("  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNonLetters() {
        assertThatThrownBy(() -> CharacterName.of("Aryn2"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
