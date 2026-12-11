
package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;

import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;

@ExtendWith(MockitoExtension.class)
class AgentPlanningServiceTest {

    @Mock
    private ChatClient.Builder chatClientBuilder;

    @Mock
    private ChatClient chatClient;

    private AgentPlanningService planningService;

    @BeforeEach
    void setUp() {
        when(chatClientBuilder.build()).thenReturn(chatClient);
        planningService = new AgentPlanningService(chatClientBuilder);
    }

    @Test
    void shouldCreatePlanWithOneTask() {

        // Given
        var userMessage = "What is the status of order 123?";

        var expectedPlan = new AgentPlan(List.of(
                new AgentTask(
                        "session-1",
                        userMessage,
                        IntentType.ORDER_STATUS,
                        "123",
                        null)));

        var promptSpec = mock(ChatClient.ChatClientRequestSpec.class);
        var callResponse = mock(ChatClient.CallResponseSpec.class);

        when(chatClient.prompt()).thenReturn(promptSpec);
        when(promptSpec.system(anyString())).thenReturn(promptSpec);
        when(promptSpec.messages(anyList())).thenReturn(promptSpec);
        when(promptSpec.user(userMessage)).thenReturn(promptSpec);
        when(promptSpec.call()).thenReturn(callResponse);
        when(callResponse.entity(AgentPlan.class)).thenReturn(expectedPlan);

        // When
        var result = planningService.createPlan(userMessage, List.of());

        // Then
        assertThat(result.tasks()).hasSize(1);
        assertThat(result.tasks().get(0).intent())
                .isEqualTo(IntentType.ORDER_STATUS);
        assertThat(result.tasks().get(0).orderId()).isEqualTo("123");

        verify(promptSpec).messages(List.of());
        verify(callResponse).entity(AgentPlan.class);
    }

    @SuppressWarnings("null")
    @Test
    void shouldCreatePlanWithMultipleTasks() {

        // Given
        var userMessage = "Tell me the status of order 123 and explain your return policy.";

        var expectedPlan = new AgentPlan(List.of(
                new AgentTask(
                        "session-1",
                        userMessage,
                        IntentType.ORDER_STATUS,
                        "123",
                        null),
                new AgentTask(
                        "session-1",
                        userMessage,
                        IntentType.GENERAL_QUESTION,
                        null,
                        null)));

        var promptSpec = mock(ChatClient.ChatClientRequestSpec.class);
        var callResponse = mock(ChatClient.CallResponseSpec.class);

        when(chatClient.prompt()).thenReturn(promptSpec);
        when(promptSpec.system(anyString())).thenReturn(promptSpec);
        when(promptSpec.messages(anyList())).thenReturn(promptSpec);
        when(promptSpec.user(userMessage)).thenReturn(promptSpec);
        when(promptSpec.call()).thenReturn(callResponse);
        when(callResponse.entity(AgentPlan.class)).thenReturn(expectedPlan);

        // When
        var result = planningService.createPlan(userMessage, List.of());

        // Then
        assertThat(result.tasks()).hasSize(2);
        assertThat(result.tasks())
                .extracting(AgentTask::intent)
                .containsExactly(
                        IntentType.ORDER_STATUS,
                        IntentType.GENERAL_QUESTION);
    }

    @Test
    void shouldPropagateExceptionWhenLlmFails() {

        // Given
        var userMessage = "What is the status of order 123?";

        var promptSpec = mock(ChatClient.ChatClientRequestSpec.class);

        when(chatClient.prompt()).thenReturn(promptSpec);
        when(promptSpec.system(anyString())).thenReturn(promptSpec);
        when(promptSpec.messages(anyList())).thenReturn(promptSpec);
        when(promptSpec.user(userMessage)).thenReturn(promptSpec);
        when(promptSpec.call())
                .thenThrow(new RuntimeException("LLM unavailable"));

        // When / Then
        assertThatThrownBy(() -> planningService.createPlan(userMessage, List.of()))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("LLM unavailable");
    }
}
