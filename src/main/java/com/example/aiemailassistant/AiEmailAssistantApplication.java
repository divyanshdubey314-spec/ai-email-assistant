package com.example.aiemailassistant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AiEmailAssistantApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiEmailAssistantApplication.class, args);
    }
}
