package eqloot.server.discord;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.jspecify.annotations.NonNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.session.ReadyEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.build.CommandData;

/** Registers every {@link SlashCommand} with Discord once the bot is ready, and dispatches them. */
class SlashCommandRegistrar extends ListenerAdapter {

    private static final Logger log = LoggerFactory.getLogger(SlashCommandRegistrar.class);

    private final DiscordProperties properties;
    private final Map<String, SlashCommand> commands;

    SlashCommandRegistrar(DiscordProperties properties, List<SlashCommand> commands) {
        this.properties = properties;
        this.commands = commands.stream()
                .collect(Collectors.toUnmodifiableMap(SlashCommand::name, Function.identity()));
    }

    @Override
    public void onReady(@NonNull ReadyEvent event) {
        List<CommandData> definitions = commands.values().stream()
                .<CommandData>map(SlashCommand::definition)
                .toList();
        if (properties.hasDevGuild()) {
            Guild guild = event.getJDA().getGuildById(properties.devGuildId());
            if (guild == null) {
                log.warn("Dev guild {} not found; is the bot a member of it?", properties.devGuildId());
                return;
            }
            guild.updateCommands().addCommands(definitions).queue();
            log.info("Registered {} slash commands in dev guild {}", definitions.size(), guild.getName());
        } else {
            event.getJDA().updateCommands().addCommands(definitions).queue();
            log.info("Registered {} global slash commands", definitions.size());
        }
    }

    @Override
    public void onSlashCommandInteraction(@NonNull SlashCommandInteractionEvent event) {
        SlashCommand command = commands.get(event.getName());
        if (command != null) {
            command.handle(event);
        }
    }
}
