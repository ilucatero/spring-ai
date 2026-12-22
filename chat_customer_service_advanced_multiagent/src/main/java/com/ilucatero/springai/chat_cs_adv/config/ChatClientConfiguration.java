package com.ilucatero.springai.chat_cs_adv.config;

import java.time.Duration;

import org.springframework.ai.chat.client.ChatClientBuilderCustomizer;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ChatClientConfiguration {

    /**
     * Customizes every auto-configured ChatClient.Builder with shared OpenAI
     * request options.
     *
     * <p>
     * Spring AI 2.0.1 has a timeout configuration regression:
     * per-request OpenAiChatOptions silently override the configured client timeout
     * with a default 60-second timeout.
     * </p>
     *
     * <p>
     * As a workaround, timeout and retry settings are explicitly configured
     * through default options to ensure consistent behavior across all agents.
     * </p>
     *
     * <p>
     * TODO: Remove this workaround once upgrading to a Spring AI version
     * containing the fix for the OpenAI timeout regression (introduced in 2.0.1).
     * At that point, prefer the standard OpenAI timeout configuration properties.
     * </p>
     */
    @Bean
    ChatClientBuilderCustomizer chatClientBuilderCustomizer(
            @Value("${multi-agent.openai.request-timeout}") Duration requestTimeout,
            @Value("${multi-agent.openai.max-retries}") Integer maxRetries) {

        return builder -> builder.defaultOptions(
                OpenAiChatOptions.builder()
                        .timeout(requestTimeout)
                        .maxRetries(maxRetries));
    }
}
