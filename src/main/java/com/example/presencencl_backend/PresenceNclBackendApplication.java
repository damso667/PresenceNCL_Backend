package com.example.presencencl_backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
/**
 * Composant du backend PresenceNCL chargé de PresenceNclBackendApplication.
 */
public class PresenceNclBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(PresenceNclBackendApplication.class, args);
    }

}
