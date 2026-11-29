package eqloot.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.StringReader;
import java.net.URI;
import java.nio.file.Path;
import java.util.Properties;

import org.junit.jupiter.api.Test;

import eqloot.shared.CharacterName;

class ClientConfigTest {

    private static Properties parse(String text) throws Exception {
        Properties properties = new Properties();
        properties.load(new StringReader(text));
        return properties;
    }

    private static final String VALID = """
            eq.logDirectory = C:/EverQuest/Logs
            eq.character = aryn
            eq.server = Frostreaver
            server.url = https://loot.example.com
            server.token = secret-token
            """;

    @Test
    void parsesAllSettings() throws Exception {
        ClientConfig config = ClientConfig.from(parse(VALID));

        assertThat(config.logDirectory()).isEqualTo(Path.of("C:/EverQuest/Logs"));
        assertThat(config.character()).isEqualTo(CharacterName.of("Aryn"));
        assertThat(config.eqServer()).isEqualTo("frostreaver");
        assertThat(config.serverUrl()).isEqualTo(URI.create("https://loot.example.com"));
        assertThat(config.serverToken()).isEqualTo("secret-token");
    }

    @Test
    void buildsTheEqLogFileName() throws Exception {
        ClientConfig config = ClientConfig.from(parse(VALID));

        assertThat(config.logFile().getFileName().toString()).isEqualTo("eqlog_Aryn_frostreaver.txt");
    }

    @Test
    void listsEveryMissingSetting() throws Exception {
        assertThatThrownBy(() -> ClientConfig.from(parse("eq.character = Aryn")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("eq.logDirectory")
                .hasMessageContaining("server.token");
    }

    @Test
    void neverPrintsTheToken() throws Exception {
        assertThat(ClientConfig.from(parse(VALID)).toString()).doesNotContain("secret-token");
    }
}
