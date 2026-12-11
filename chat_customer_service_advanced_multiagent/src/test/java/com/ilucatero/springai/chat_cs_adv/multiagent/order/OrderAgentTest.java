
package com.ilucatero.springai.chat_cs_adv.multiagent.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;

import com.ilucatero.springai.chat_cs_adv.app.model.OrderToolSet;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;

@ExtendWith(MockitoExtension.class)
class OrderAgentTest {

    @Mock
    private ChatClient.Builder chatClientBuilder;

    @Mock
    private ChatClient chatClient;

    @Mock
    private OrderToolSet orderToolSet;

    private OrderAgent orderAgent;

    @BeforeEach
    void setUp() {
        when(chatClientBuilder.build()).thenReturn(chatClient);
        orderAgent = new OrderAgent(chatClientBuilder, orderToolSet);
    }

    @Test
    void shouldReturnSuccessfulResult() {

        var promptSpec = mock(ChatClient.ChatClientRequestSpec.class);
        var userSpec = mock(ChatClient.ChatClientRequestSpec.class);
        var callResponse = mock(ChatClient.CallResponseSpec.class);

        Object[] tools = { new Object() };

        when(orderToolSet.getTools()).thenReturn(tools);

        when(chatClient.prompt()).thenReturn(promptSpec);
        when(promptSpec.system(anyString())).thenReturn(userSpec);
        when(userSpec.messages(anyList())).thenReturn(userSpec);
        when(userSpec.user(anyString())).thenReturn(userSpec);
        when(userSpec.tools(any(Object[].class))).thenReturn(userSpec);
        when(userSpec.call()).thenReturn(callResponse);
        when(callResponse.content()).thenReturn("Order 123 is processing.");

        var task = new AgentTask(
                "session-1",
                "What is the status of order 123?");

        var result = orderAgent.execute(task);

        assertThat(result.success()).isTrue();
        assertThat(result.agentName()).isEqualTo("OrderAgent");
        assertThat(result.response()).isEqualTo("Order 123 is processing.");
        assertThat(result.error()).isNull();

        verify(orderToolSet).getTools();
        verify(userSpec).messages(task.conversationHistory());
        verify(userSpec).tools(tools);
    }

    @Test
    void shouldReturnFailureWhenChatClientThrowsException() {

        when(chatClient.prompt()).thenThrow(
                new RuntimeException("LLM unavailable"));

        var task = new AgentTask(
                "session-1",
                "What is the status of order 123?");

        var result = orderAgent.execute(task);

        assertThat(result.success()).isFalse();
        assertThat(result.agentName()).isEqualTo("OrderAgent");
        assertThat(result.response()).isNull();
        assertThat(result.error()).isEqualTo("LLM unavailable");

        verify(orderToolSet, never()).getTools();
    }
}
