package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import java.util.List;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.stereotype.Service;

import com.ilucatero.springai.chat_cs_adv.app.repository.SystemPromptRepository;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;

@Service
public class AgentPlanningService {

    private final ChatClient chatClient;

    public AgentPlanningService(ChatClient.Builder builder) {
        this.chatClient = builder.build();
    }

    public AgentPlan createPlan(String userMessage, List<Message> conversationHistory) {

        return chatClient.prompt()
                .system(SystemPromptRepository.getAgentPlanningPrompt())
                .messages(conversationHistory == null ? List.of() : conversationHistory)
                .user(userMessage)
                .call()
                .entity(AgentPlan.class);
    }
}
