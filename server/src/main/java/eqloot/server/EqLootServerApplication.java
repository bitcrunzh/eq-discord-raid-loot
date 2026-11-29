package eqloot.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class EqLootServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(EqLootServerApplication.class, args);
    }
}
