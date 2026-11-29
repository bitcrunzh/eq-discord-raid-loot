package eqloot.server.discord;

import org.springframework.stereotype.Component;

import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/** {@code /ping}: checks that the bot is alive. */
@Component
class PingCommand implements SlashCommand {

    static final String REPLY = "Pong! The raid loot bot is online.";

    @Override
    public SlashCommandData definition() {
        return Commands.slash("ping", "Check that the raid loot bot is online");
    }

    @Override
    public void handle(SlashCommandInteractionEvent event) {
        event.reply(REPLY).setEphemeral(true).queue();
    }
}
