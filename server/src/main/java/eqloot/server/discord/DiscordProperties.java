package eqloot.server.discord;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Discord settings from the environment.
 *
 * @param botToken    bot token; when blank the bot is not started (tests, local web-only runs)
 * @param devGuildId  optional Discord server id where slash commands are registered instantly
 *                    during development; when blank they are registered globally
 */
@ConfigurationProperties(prefix = "discord")
public record DiscordProperties(String botToken, String devGuildId) {

    public boolean hasBotToken() {
        return botToken != null && !botToken.isBlank();
    }

    public boolean hasDevGuild() {
        return devGuildId != null && !devGuildId.isBlank();
    }
}
