package com.example.aimatcher.config;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Reports which AI provider the application is pointed at, once, at startup.
 *
 * A missing or mistyped API key is by far the most common setup problem, and without
 * this the first symptom is an opaque HTTP 400 from the provider on the first request.
 * Stating the configuration up front turns that into an immediate answer.
 *
 * The key itself is never logged. Only whether one is present, and its length, which is
 * enough to tell "not set" from "pasted incompletely" without exposing the secret.
 */
@Slf4j
@Component
public class AiConfigurationLogger {

    private static final String UNSET_PLACEHOLDER = "not-set";

    private final String apiKey;
    private final String baseUrl;
    private final String chatModel;
    private final String embeddingModel;

    public AiConfigurationLogger(
            @Value("${spring.ai.openai.api-key:}") String apiKey,
            @Value("${spring.ai.openai.base-url:https://api.openai.com}") String baseUrl,
            @Value("${spring.ai.openai.chat.options.model:unknown}") String chatModel,
            @Value("${spring.ai.openai.embedding.options.model:unknown}") String embeddingModel) {
        this.apiKey = apiKey;
        this.baseUrl = baseUrl;
        this.chatModel = chatModel;
        this.embeddingModel = embeddingModel;
    }

    @PostConstruct
    void reportConfiguration() {
        log.info("AI provider endpoint : {}", baseUrl);
        log.info("AI chat model        : {}", chatModel);
        log.info("AI embedding model   : {}", embeddingModel);

        if (apiKey == null || apiKey.isBlank() || UNSET_PLACEHOLDER.equals(apiKey)) {
            log.warn("AI API key           : NOT SET. Every AI request will fail. "
                    + "Set the environment variable for your provider "
                    + "(GEMINI_API_KEY by default), then restart the application.");
            return;
        }

        if (apiKey.length() < 20) {
            log.warn("AI API key           : present but only {} characters, which looks "
                    + "truncated. Check the value was pasted in full.", apiKey.length());
            return;
        }

        log.info("AI API key           : present ({} characters)", apiKey.length());
    }
}
