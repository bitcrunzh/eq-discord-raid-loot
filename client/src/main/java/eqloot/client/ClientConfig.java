package eqloot.client;

import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import eqloot.shared.CharacterName;

/**
 * Settings for the EQ client agent, read from a {@code .properties} file.
 *
 * <pre>
 * eq.logDirectory = C:/EverQuest/Logs
 * eq.character    = Aryn
 * eq.server       = frostreaver
 * server.url      = https://loot.example.com
 * server.token    = (issued on the website)
 * </pre>
 */
public record ClientConfig(
        Path logDirectory,
        CharacterName character,
        String eqServer,
        URI serverUrl,
        String serverToken) {

    static final String LOG_DIRECTORY = "eq.logDirectory";
    static final String CHARACTER = "eq.character";
    static final String EQ_SERVER = "eq.server";
    static final String SERVER_URL = "server.url";
    static final String SERVER_TOKEN = "server.token";

    public static ClientConfig load(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Properties properties = new Properties();
            properties.load(reader);
            return from(properties);
        }
    }

    public static ClientConfig from(Properties properties) {
        List<String> missing = new ArrayList<>();
        for (String key : List.of(LOG_DIRECTORY, CHARACTER, EQ_SERVER, SERVER_URL, SERVER_TOKEN)) {
            String value = properties.getProperty(key);
            if (value == null || value.isBlank()) {
                missing.add(key);
            }
        }
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Missing settings: " + String.join(", ", missing));
        }
        return new ClientConfig(
                Path.of(properties.getProperty(LOG_DIRECTORY).strip()),
                CharacterName.of(properties.getProperty(CHARACTER)),
                properties.getProperty(EQ_SERVER).strip().toLowerCase(java.util.Locale.ROOT),
                URI.create(properties.getProperty(SERVER_URL).strip()),
                properties.getProperty(SERVER_TOKEN).strip());
    }

    /** The log file EverQuest writes for this character, for example {@code eqlog_Aryn_frostreaver.txt}. */
    public Path logFile() {
        return logDirectory.resolve("eqlog_" + character + "_" + eqServer + ".txt");
    }

    /** Never print the token itself. */
    @Override
    public String toString() {
        return "ClientConfig[logDirectory=%s, character=%s, eqServer=%s, serverUrl=%s, serverToken=%s]"
                .formatted(logDirectory, character, eqServer, serverUrl, serverToken.isEmpty() ? "" : "****");
    }
}
