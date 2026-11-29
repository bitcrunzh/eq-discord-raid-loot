package eqloot.server.discord;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DiscordPropertiesTest {

    @Test
    void blankTokenMeansNoBot() {
        assertThat(new DiscordProperties("", null).hasBotToken()).isFalse();
        assertThat(new DiscordProperties("  ", null).hasBotToken()).isFalse();
        assertThat(new DiscordProperties("abc", null).hasBotToken()).isTrue();
    }

    @Test
    void devGuildIsOptional() {
        assertThat(new DiscordProperties("abc", "").hasDevGuild()).isFalse();
        assertThat(new DiscordProperties("abc", "123").hasDevGuild()).isTrue();
    }
}
