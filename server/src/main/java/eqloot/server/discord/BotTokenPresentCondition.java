package eqloot.server.discord;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/** Matches only when a non-blank {@code discord.bot-token} is configured. */
class BotTokenPresentCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String token = context.getEnvironment().getProperty("discord.bot-token");
        return token != null && !token.isBlank();
    }
}
