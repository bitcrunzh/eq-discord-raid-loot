package eqloot.server.discord;

import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

/** A slash command the bot registers and handles. */
public interface SlashCommand {

    /** The command definition sent to Discord. */
    SlashCommandData definition();

    void handle(SlashCommandInteractionEvent event);

    default String name() {
        return definition().getName();
    }
}
