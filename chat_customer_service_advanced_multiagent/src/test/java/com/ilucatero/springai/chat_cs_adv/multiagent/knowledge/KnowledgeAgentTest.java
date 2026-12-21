
package com.ilucatero.springai.chat_cs_adv.multiagent.knowledge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.tool.ToolCallback;

import com.ilucatero.springai.chat_cs_adv.app.McpToolRegistry;
import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;
import com.ilucatero.springai.chat_cs_adv.app.model.OrderToolSet;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import com.ilucatero.springai.chat_cs_adv_rag.KnowledgeService;

@ExtendWith(MockitoExtension.class)
class KnowledgeAgentTest {

    @Mock
    private ChatClient.Builder chatClientBuilder;
    @Mock
    private ChatClient chatClient;
    @Mock
    private KnowledgeService knowledgeService;
    @Mock
    private OrderToolSet orderToolSet;
    @Mock
    private McpToolRegistry mcpToolRegistry;

    private KnowledgeAgent knowledgeAgent;

    @BeforeEach
    void setUp() {
        when(chatClientBuilder.build()).thenReturn(chatClient);

        knowledgeAgent = new KnowledgeAgent(
                chatClientBuilder,
                knowledgeService,
                orderToolSet,
                mcpToolRegistry);
    }

    @Test
    void shouldReturnSuccessfulResultWhenContextIsAvailable() {

        var promptSpec = mock(ChatClient.ChatClientRequestSpec.class);
        var userSpec = mock(ChatClient.ChatClientRequestSpec.class);
        var callResponse = mock(ChatClient.CallResponseSpec.class);

        when(knowledgeService.retrieveContext(anyString()))
                .thenReturn("Customers have 30 calendar days to return products.");

        // Configure business and MCP tools.
        when(orderToolSet.getTools()).thenReturn(new Object[0]);
        when(mcpToolRegistry.getToolCallbacks()).thenReturn(new ToolCallback[0]);

        // Configure ChatClient.
        when(chatClient.prompt()).thenReturn(promptSpec);
        when(promptSpec.system(anyString())).thenReturn(userSpec);
        when(userSpec.tools(any(Object[].class))).thenReturn(userSpec);
        when(userSpec.messages(anyList())).thenReturn(userSpec);
        when(userSpec.user(anyString())).thenReturn(userSpec);
        when(userSpec.call()).thenReturn(callResponse);
        when(callResponse.content())
                .thenReturn("Customers have 30 calendar days to return products.");

        var task = new AgentTask(
                "session-1",
                "How many days do customers have to return products?");

        var result = knowledgeAgent.execute(task);

        assertThat(result.success())
                .as("KnowledgeAgent error: " + result.error())
                .isTrue();

        assertThat(result.agentName()).isEqualTo("KnowledgeAgent");
        assertThat(result.response()).contains("30 calendar days");
        assertThat(result.error()).isNull();

        verify(knowledgeService).retrieveContext(task.userMessage());
        verify(orderToolSet).getTools();
        verify(mcpToolRegistry).getToolCallbacks();
        verify(chatClient).prompt();
    }

    @Test
    void shouldNotCallLlmWhenContextIsEmpty() {

        when(knowledgeService.retrieveContext(anyString()))
                .thenReturn("");

        var task = new AgentTask(
                "session-1",
                "What is the return policy?");

        var result = knowledgeAgent.execute(task);

        assertThat(result.success()).isTrue();
        assertThat(result.agentName()).isEqualTo("KnowledgeAgent");
        assertThat(result.response()).contains("don't have enough");
        assertThat(result.error()).isNull();

        verify(chatClient, never()).prompt();
        verify(orderToolSet, never()).getTools();
        verify(mcpToolRegistry, never()).getToolCallbacks();
    }

    @Test
    void shouldReturnFailureWhenKnowledgeServiceThrowsException() {

        when(knowledgeService.retrieveContext(anyString()))
                .thenThrow(new RuntimeException("RAG unavailable"));

        var task = new AgentTask(
                "session-1",
                "What is the return policy?");

        var result = knowledgeAgent.execute(task);

        assertThat(result.success()).isFalse();
        assertThat(result.agentName()).isEqualTo("KnowledgeAgent");
        assertThat(result.response()).isNull();
        assertThat(result.error()).isEqualTo("RAG unavailable");

        verify(chatClient, never()).prompt();
        verify(orderToolSet, never()).getTools();
        verify(mcpToolRegistry, never()).getToolCallbacks();
    }

    @Test
    void shouldIncludeDependencyResultsInLlmSystemPrompt() {

        // Given
        var promptSpec = mock(ChatClient.ChatClientRequestSpec.class);
        var userSpec = mock(ChatClient.ChatClientRequestSpec.class);
        var callResponse = mock(ChatClient.CallResponseSpec.class);

        when(knowledgeService.retrieveContext(anyString()))
                .thenReturn("Shipping information is available.");

        when(orderToolSet.getTools()).thenReturn(new Object[0]);
        when(mcpToolRegistry.getToolCallbacks()).thenReturn(new ToolCallback[0]);

        when(chatClient.prompt()).thenReturn(promptSpec);
        when(promptSpec.system(anyString())).thenReturn(userSpec);
        when(userSpec.tools(any(Object[].class))).thenReturn(userSpec);
        when(userSpec.messages(anyList())).thenReturn(userSpec);
        when(userSpec.user(anyString())).thenReturn(userSpec);
        when(userSpec.call()).thenReturn(callResponse);
        when(callResponse.content())
                .thenReturn("Your order has already been shipped.");

        var orderResult = new AgentResult(
                "OrderAgent",
                true,
                "Order 123 is shipped.",
                null,
                null);

        var task = new AgentTask(
                "task-2",
                "session-1",
                "Explain the shipping situation for order 123.",
                IntentType.GENERAL_QUESTION,
                null,
                null,
                List.of(),
                List.of("task-1"),
                List.of(orderResult));

        // When
        var result = knowledgeAgent.execute(task);

        // Then
        assertThat(result.success()).isTrue();

        assertThat(result.response())
                .contains("already been shipped");

        // Verify that the previous agent's result was included
        // in the system prompt sent to the LLM.
        ArgumentCaptor<String> systemPromptCaptor = ArgumentCaptor.forClass(String.class);

        verify(promptSpec).system(systemPromptCaptor.capture());

        assertThat(systemPromptCaptor.getValue())
                .contains("Information obtained from previously executed agents")
                .contains("OrderAgent")
                .contains("SUCCESS")
                .contains("Order 123 is shipped.");
    }
}
