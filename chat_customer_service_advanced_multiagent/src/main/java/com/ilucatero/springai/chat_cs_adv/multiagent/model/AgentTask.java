package com.ilucatero.springai.chat_cs_adv.multiagent.model;

import java.util.List;

import org.springframework.ai.chat.messages.Message;

import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;

/**
 * Represents a task assigned to a specialized agent.
 *
 * A task can have mandatory and optional dependencies.
 */
public record AgentTask(
        String taskId,
        String sessionId,
        String userMessage,
        IntentType intent,
        String orderId,
        String reason,
        List<Message> conversationHistory,
        List<String> dependsOn,
        List<String> optionalDependsOn,
        List<AgentResult> dependencyResults) {

    public AgentTask(String sessionId, String userMessage) {
        this(null, sessionId, userMessage, null, null, null,
                List.of(), List.of(), List.of(), List.of());
    }

    public AgentTask(
            String sessionId,
            String userMessage,
            IntentType intent,
            String orderId,
            String reason) {

        this(null, sessionId, userMessage, intent, orderId, reason,
                List.of(), List.of(), List.of(), List.of());
    }

    public AgentTask(
            String sessionId,
            String userMessage,
            IntentType intent,
            String orderId,
            String reason,
            List<Message> conversationHistory) {

        this(null, sessionId, userMessage, intent, orderId, reason,
                conversationHistory, List.of(), List.of(), List.of());
    }

    // Compatibility constructor: previous 8-argument version.
    public AgentTask(
            String taskId,
            String sessionId,
            String userMessage,
            IntentType intent,
            String orderId,
            String reason,
            List<Message> conversationHistory,
            List<String> dependsOn) {

        this(taskId, sessionId, userMessage, intent, orderId, reason,
                conversationHistory, dependsOn, List.of(), List.of());
    }

    // Compatibility constructor: previous 9-argument version.
    public AgentTask(
            String taskId,
            String sessionId,
            String userMessage,
            IntentType intent,
            String orderId,
            String reason,
            List<Message> conversationHistory,
            List<String> dependsOn,
            List<AgentResult> dependencyResults) {

        this(taskId, sessionId, userMessage, intent, orderId, reason,
                conversationHistory, dependsOn, List.of(), dependencyResults);
    }

    public AgentTask {
        conversationHistory = conversationHistory == null
                ? List.of()
                : List.copyOf(conversationHistory);

        dependsOn = dependsOn == null
                ? List.of()
                : List.copyOf(dependsOn);

        optionalDependsOn = optionalDependsOn == null
                ? List.of()
                : List.copyOf(optionalDependsOn);

        dependencyResults = dependencyResults == null
                ? List.of()
                : List.copyOf(dependencyResults);
    }
}
