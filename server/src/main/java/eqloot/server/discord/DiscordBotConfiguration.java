package eqloot.server.discord;

import java.util.EnumSet;
import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.requests.GatewayIntent;

/** Starts the Discord bot when a bot token is configured. */
@Configuration(proxyBeanMethods = false)
@Conditional(BotTokenPresentCondition.class)
class DiscordBotConfiguration {

    @Bean
    SlashCommandRegistrar slashCommandRegistrar(DiscordProperties properties, List<SlashCommand> commands) {
        return new SlashCommandRegistrar(properties, commands);
    }

    @Bean(destroyMethod = "shutdown")
    JDA jda(DiscordProperties properties, List<ListenerAdapter> listeners) {
        // Slash commands, buttons and select menus need no privileged gateway intents.
        return JDABuilder.createLight(properties.botToken(), EnumSet.noneOf(GatewayIntent.class))
                .addEventListeners(listeners.toArray())
                .build();
    }
}
