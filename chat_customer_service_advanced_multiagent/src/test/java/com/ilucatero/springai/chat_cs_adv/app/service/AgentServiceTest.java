
package com.ilucatero.springai.chat_cs_adv.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.model.tool.ToolCallingManager;

import com.ilucatero.springai.chat_cs_adv.app.model.AgentRequest;
import com.ilucatero.springai.chat_cs_adv.app.model.AgentResponse;
import com.ilucatero.springai.chat_cs_adv.app.model.OrderToolSet;
import com.ilucatero.springai.chat_cs_adv.app.model.ToolExecutionInfo;
import com.ilucatero.springai.chat_cs_adv.app.repository.OrderRepository;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.supervisor.SupervisorAgent;

class AgentServiceTest {

    private AgentService agentService;

    private SupervisorAgent supervisorAgent;
    private ChatMemory chatMemory;
    private OrderCancellationWorkflowService cancellationWorkflowService;
    private ToolExecutionInfo.Recorder recorder;

    @BeforeEach
    void setUp() {

        chatMemory = mock(ChatMemory.class);

        var orderRepository = mock(OrderRepository.class);
        var toolCallingManager = mock(ToolCallingManager.class);
        var orderToolSet = mock(OrderToolSet.class);

        supervisorAgent = mock(SupervisorAgent.class);
        cancellationWorkflowService = mock(OrderCancellationWorkflowService.class);

        // A real recorder is required because AgentService calls start() and stop().
        recorder = new ToolExecutionInfo.Recorder();
        when(orderToolSet.toolExecutionRecorder()).thenReturn(recorder);

        when(chatMemory.get(anyString())).thenReturn(List.of());

        when(supervisorAgent.execute(anyString(), anyString(), anyList()))
                .thenReturn(new AgentResult(
                        "OrderAgent",
                        true,
                        "Order status retrieved successfully.",
                        null,
                        null));

        when(cancellationWorkflowService.getConfirmation(anyString(), anyString()))
                .thenThrow(new IllegalArgumentException("Invalid confirmation"));

        agentService = new AgentService(
                chatMemory,
                orderRepository,
                toolCallingManager,
                orderToolSet,
                supervisorAgent,
                cancellationWorkflowService);
    }

    @Test
    void shouldDelegateTaskToSupervisorAndReturnSuccessfulResponse() {

        // Given
        var request = new AgentRequest(
                "What is the status of order 123?",
                "session-123");

        // When
        var response = agentService.executeTask(request);

        // Then
        assertThat(response.status()).isEqualTo(AgentResponse.Status.COMPLETED);
        assertThat(response.answer()).isEqualTo("Order status retrieved successfully.");
        assertThat(response.sessionId()).isEqualTo("session-123");
        assertThat(response.toolExecutions()).isEmpty();

        verify(supervisorAgent).execute(
                eq("session-123"),
                eq(request.message()),
                anyList());
    }

    @Test
    void shouldReturnFailedResponseWhenSupervisorFails() {

        // Given
        when(supervisorAgent.execute(anyString(), anyString(), anyList()))
                .thenReturn(new AgentResult(
                        "OrderAgent",
                        false,
                        null,
                        "Order service unavailable",
                        null));

        var request = new AgentRequest(
                "What is the status of order 123?",
                "session-error");

        // When
        var response = agentService.executeTask(request);

        // Then
        assertThat(response.status()).isEqualTo(AgentResponse.Status.FAILED);
        assertThat(response.answer()).contains("Order service unavailable");
        assertThat(response.sessionId()).isEqualTo("session-error");
    }

    @Test
    void shouldCreateSessionWhenSessionIdIsMissing() {

        // Given
        var request = new AgentRequest("Hello", null);

        // When
        var response = agentService.executeTask(request);

        // Then
        assertThat(response.status()).isEqualTo(AgentResponse.Status.COMPLETED);
        assertThat(response.sessionId()).isNotBlank();

        verify(supervisorAgent).execute(
                eq(response.sessionId()),
                eq("Hello"),
                anyList());
    }

    @Test
    void confirmationWithoutPreparedCancellationExpires() {

        // When
        var response = agentService.confirmCancellation(
                "session-1",
                "invalid-confirmation-id");

        // Then
        assertThat(response.status())
                .isEqualTo(AgentResponse.Status.CONFIRMATION_EXPIRED);

        assertThat(response.toolExecutions()).isEmpty();
        assertThat(response.sessionId()).isEqualTo("session-1");
    }
}
