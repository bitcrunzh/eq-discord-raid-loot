package eqloot.server.discord;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PingCommandTest {

    @Test
    void definesThePingCommand() {
        PingCommand command = new PingCommand();

        assertThat(command.name()).isEqualTo("ping");
        assertThat(command.definition().getDescription()).isNotBlank();
    }
}
