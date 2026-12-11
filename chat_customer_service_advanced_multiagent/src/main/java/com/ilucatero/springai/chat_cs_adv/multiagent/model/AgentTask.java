package com.ilucatero.springai.chat_cs_adv.multiagent.model;

import java.util.List;

import org.springframework.ai.chat.messages.Message;

import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;

public record AgentTask(
        String sessionId,
        String userMessage,
        IntentType intent,
        String orderId,
        String reason,
        List<Message> conversationHistory) {

    public AgentTask(String sessionId, String userMessage) {
        this(sessionId, userMessage, null, null, null, List.of());
    }

    public AgentTask(
            String sessionId,
            String userMessage,
            IntentType intent,
            String orderId,
            String reason) {

        this(sessionId, userMessage, intent, orderId, reason, List.of());
    }

    public AgentTask {
        conversationHistory = conversationHistory == null
                ? List.of()
                : List.copyOf(conversationHistory);
    }
}
