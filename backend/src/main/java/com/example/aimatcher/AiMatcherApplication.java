package com.example.aimatcher;

import com.example.aimatcher.config.ScoringProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(ScoringProperties.class)
public class AiMatcherApplication {

    public static void main(String[] args) {
        SpringApplication.run(AiMatcherApplication.class, args);
    }
}
