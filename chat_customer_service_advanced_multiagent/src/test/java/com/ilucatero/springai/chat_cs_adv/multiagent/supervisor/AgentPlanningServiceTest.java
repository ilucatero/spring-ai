
package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.TaskPriority;

@ExtendWith(MockitoExtension.class)
class AgentPlanningServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();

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

    @SuppressWarnings("null")
    @Test
    void shouldCreatePlanWithThreeDifferentTasks() {

        // Given
        var userMessage = """
                Check order 123, explain the return policy,
                and cancel order 456 because I changed my mind.
                """;

        var expectedPlan = new AgentPlan(List.of(
                new AgentTask(
                        "session-1",
                        "Check the status of order 123.",
                        IntentType.ORDER_STATUS,
                        "123",
                        null),
                new AgentTask(
                        "session-1",
                        "Explain the return policy.",
                        IntentType.GENERAL_QUESTION,
                        null,
                        null),
                new AgentTask(
                        "session-1",
                        "Cancel order 456 because I changed my mind.",
                        IntentType.CANCEL_ORDER,
                        "456",
                        "I changed my mind.")));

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
        assertThat(result.tasks()).hasSize(3);

        assertThat(result.tasks())
                .extracting(AgentTask::intent)
                .containsExactly(
                        IntentType.ORDER_STATUS,
                        IntentType.GENERAL_QUESTION,
                        IntentType.CANCEL_ORDER);

        assertThat(result.tasks().get(0).orderId()).isEqualTo("123");
        assertThat(result.tasks().get(0).userMessage())
                .isEqualTo("Check the status of order 123.");

        assertThat(result.tasks().get(1).orderId()).isNull();
        assertThat(result.tasks().get(1).userMessage())
                .isEqualTo("Explain the return policy.");

        assertThat(result.tasks().get(2).orderId()).isEqualTo("456");
        assertThat(result.tasks().get(2).reason())
                .isEqualTo("I changed my mind.");
        assertThat(result.tasks().get(2).userMessage())
                .isEqualTo("Cancel order 456 because I changed my mind.");

        verify(promptSpec).messages(List.of());
        verify(callResponse).entity(AgentPlan.class);
    }

    @Test
    void shouldCreatePlanWithTaskDependencies() {

        // Given
        var userMessage = "Check the status of order 123 and tell me if I can cancel it.";

        var expectedPlan = new AgentPlan(List.of(
                new AgentTask(
                        "task-1",
                        "session-1",
                        "Check the status of order 123.",
                        IntentType.ORDER_STATUS,
                        "123",
                        null,
                        List.of(),
                        List.of()),
                new AgentTask(
                        "task-2",
                        "session-1",
                        "Based on the status of order 123, explain whether it can be cancelled.",
                        IntentType.GENERAL_QUESTION,
                        "123",
                        null,
                        List.of(),
                        List.of("task-1"))));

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

        var firstTask = result.tasks().get(0);

        assertThat(firstTask.taskId()).isEqualTo("task-1");
        assertThat(firstTask.intent()).isEqualTo(IntentType.ORDER_STATUS);
        assertThat(firstTask.dependsOn()).isEmpty();

        var secondTask = result.tasks().get(1);

        assertThat(secondTask.taskId()).isEqualTo("task-2");
        assertThat(secondTask.intent()).isEqualTo(IntentType.GENERAL_QUESTION);
        assertThat(secondTask.dependsOn()).containsExactly("task-1");

        verify(promptSpec).messages(List.of());
        verify(callResponse).entity(AgentPlan.class);
    }

    @Test
    void shouldReturnEmptyPlanWhenLlmReturnsNoTasks() {

        // Given
        var userMessage = "What is the status of order 123?";

        var expectedPlan = new AgentPlan(List.of());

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
        assertThat(result).isNotNull();
        assertThat(result.tasks()).isEmpty();

        verify(callResponse).entity(AgentPlan.class);
    }

    @Test
    void shouldIncludeOptionalDependencyRulesInPlanningPrompt() {

        // Given
        var userMessage = "Check order 123 and explain the return policy.";

        var expectedPlan = new AgentPlan(List.of());

        var promptSpec = mock(ChatClient.ChatClientRequestSpec.class);
        var callResponse = mock(ChatClient.CallResponseSpec.class);

        when(chatClient.prompt()).thenReturn(promptSpec);
        when(promptSpec.system(anyString())).thenReturn(promptSpec);
        when(promptSpec.messages(anyList())).thenReturn(promptSpec);
        when(promptSpec.user(userMessage)).thenReturn(promptSpec);
        when(promptSpec.call()).thenReturn(callResponse);
        when(callResponse.entity(AgentPlan.class)).thenReturn(expectedPlan);

        // When
        planningService.createPlan(userMessage, List.of());

        // Then
        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);

        verify(promptSpec).system(promptCaptor.capture());

        assertThat(promptCaptor.getValue())
                .contains("optionalDependsOn")
                .contains("dependsOn for mandatory dependencies")
                .contains("optionalDependsOn for optional dependencies")
                .contains("If that dependency fails, the current task must still execute.");
    }

    @Test
    void shouldPreserveOptionalDependenciesInAgentPlan() {

        // Given
        var optionalDependencies = List.of("task-1");

        var task = new AgentTask(
                "task-2",
                "session-1",
                "Explain the return policy using the order status if available.",
                IntentType.GENERAL_QUESTION,
                null,
                null,
                List.of(),
                List.of(),
                optionalDependencies,
                List.of(),
                TaskPriority.NORMAL);

        var expectedPlan = new AgentPlan(List.of(task));

        var promptSpec = mock(ChatClient.ChatClientRequestSpec.class);
        var callResponse = mock(ChatClient.CallResponseSpec.class);

        when(chatClient.prompt()).thenReturn(promptSpec);
        when(promptSpec.system(anyString())).thenReturn(promptSpec);
        when(promptSpec.messages(anyList())).thenReturn(promptSpec);
        when(promptSpec.user(anyString())).thenReturn(promptSpec);
        when(promptSpec.call()).thenReturn(callResponse);
        when(callResponse.entity(AgentPlan.class)).thenReturn(expectedPlan);

        // When
        var result = planningService.createPlan(
                "Check order 123 and explain the return policy.",
                List.of());

        // Then
        assertThat(result).isNotNull();
        assertThat(result.tasks()).hasSize(1);
        assertThat(result.tasks().get(0).optionalDependsOn())
                .containsExactly("task-1");
        assertThat(result.tasks().get(0).dependsOn()).isEmpty();
        assertThat(result.tasks().get(0).priority()).isEqualTo(TaskPriority.NORMAL);

        verify(callResponse).entity(AgentPlan.class);
    }

}
