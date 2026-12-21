package com.ilucatero.springai.chat_cs_adv.multiagent.model;

import java.util.List;

import org.springframework.ai.chat.messages.Message;

import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;

/**
 * Represents a task assigned to a specialized agent.
 *
 * A task can depend on other tasks and receive their execution results.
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
        List<AgentResult> dependencyResults) {

    /**
     * Constructor for a basic task.
     */
    public AgentTask(String sessionId, String userMessage) {
        this(
                null,
                sessionId,
                userMessage,
                null,
                null,
                null,
                List.of(),
                List.of(),
                List.of());
    }

    /**
     * Constructor for a task with intent information.
     */
    public AgentTask(
            String sessionId,
            String userMessage,
            IntentType intent,
            String orderId,
            String reason) {

        this(
                null,
                sessionId,
                userMessage,
                intent,
                orderId,
                reason,
                List.of(),
                List.of(),
                List.of());
    }

    /**
     * Constructor for a task with conversation history.
     */
    public AgentTask(
            String sessionId,
            String userMessage,
            IntentType intent,
            String orderId,
            String reason,
            List<Message> conversationHistory) {

        this(
                null,
                sessionId,
                userMessage,
                intent,
                orderId,
                reason,
                conversationHistory,
                List.of(),
                List.of());
    }

    /**
     * Backward-compatible constructor with task ID and dependencies.
     */
    public AgentTask(
            String taskId,
            String sessionId,
            String userMessage,
            IntentType intent,
            String orderId,
            String reason,
            List<Message> conversationHistory,
            List<String> dependsOn) {

        this(
                taskId,
                sessionId,
                userMessage,
                intent,
                orderId,
                reason,
                conversationHistory,
                dependsOn,
                List.of());
    }

    /**
     * Ensures all collection fields are immutable and never null.
     */
    public AgentTask {
        conversationHistory = conversationHistory == null
                ? List.of()
                : List.copyOf(conversationHistory);

        dependsOn = dependsOn == null
                ? List.of()
                : List.copyOf(dependsOn);

        dependencyResults = dependencyResults == null
                ? List.of()
                : List.copyOf(dependencyResults);
    }
}
