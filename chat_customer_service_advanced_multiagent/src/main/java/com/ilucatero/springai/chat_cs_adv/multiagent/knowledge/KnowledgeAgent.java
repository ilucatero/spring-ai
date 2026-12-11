
package com.ilucatero.springai.chat_cs_adv.multiagent.knowledge;

import java.util.Arrays;
import java.util.stream.Stream;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import com.ilucatero.springai.chat_cs_adv.app.McpToolRegistry;
import com.ilucatero.springai.chat_cs_adv.app.model.OrderToolSet;
import com.ilucatero.springai.chat_cs_adv.app.repository.SystemPromptRepository;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import com.ilucatero.springai.chat_cs_adv_rag.KnowledgeService;

@Component
public class KnowledgeAgent {

    private final ChatClient chatClient;
    private final KnowledgeService knowledgeService;
    private final OrderToolSet orderToolSet;
    private final McpToolRegistry mcpToolRegistry;

    public KnowledgeAgent(
            ChatClient.Builder chatClientBuilder,
            KnowledgeService knowledgeService,
            OrderToolSet orderToolSet,
            McpToolRegistry mcpToolRegistry) {

        this.chatClient = chatClientBuilder.build();
        this.knowledgeService = knowledgeService;
        this.orderToolSet = orderToolSet;
        this.mcpToolRegistry = mcpToolRegistry;
    }

    public AgentResult execute(AgentTask task) {

        try {

            // 1. Retrieve relevant knowledge from the RAG module.
            String context = knowledgeService.retrieveContext(task.userMessage());

            // 2. Do not generate an answer without relevant context.
            if (context == null || context.isBlank()) {
                return new AgentResult(
                        "KnowledgeAgent",
                        true,
                        "I don't have enough relevant information to answer this question.",
                        null,
                        null);
            }

            // 3. Combine business tools and MCP tools.
            Object[] tools = Stream.concat(
                    Stream.of(orderToolSet.getTools()),
                    Arrays.stream(mcpToolRegistry.getToolCallbacks()))
                    .toArray();

            // 4. Reuse the application's existing system prompt
            // and append the RAG instructions and retrieved context.
            String systemPrompt = SystemPromptRepository.getSystemPrompt()
                    + SystemPromptRepository.getKnowledgeInstructions()
                    + SystemPromptRepository.getKnowledgeContext(context);

            // 5. Generate an answer using conversation history and tools.
            var response = chatClient.prompt()
                    .system(systemPrompt)
                    .tools(tools)
                    .messages(task.conversationHistory())
                    .user(task.userMessage())
                    .call()
                    .content();

            return new AgentResult(
                    "KnowledgeAgent",
                    true,
                    response,
                    null,
                    null);

        } catch (Exception exception) {

            return new AgentResult(
                    "KnowledgeAgent",
                    false,
                    null,
                    exception.getMessage(),
                    null);
        }
    }
}
