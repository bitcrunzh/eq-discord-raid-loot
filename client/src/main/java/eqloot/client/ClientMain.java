package eqloot.client;

import java.nio.file.Path;

/** Entry point of the EQ client agent. For now it only reads and prints its settings. */
public final class ClientMain {

    private ClientMain() {
    }

    public static void main(String[] args) throws Exception {
        Path configFile = Path.of(args.length > 0 ? args[0] : "client.properties");
        ClientConfig config = ClientConfig.load(configFile);
        System.out.println("Loaded " + configFile.toAbsolutePath());
        System.out.println(config);
        System.out.println("Log file: " + config.logFile());
    }
}
