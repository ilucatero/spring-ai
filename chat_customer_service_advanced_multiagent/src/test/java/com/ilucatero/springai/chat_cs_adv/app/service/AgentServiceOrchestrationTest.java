
package com.ilucatero.springai.chat_cs_adv.app.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.model.tool.ToolCallingManager;

import com.ilucatero.springai.chat_cs_adv.app.model.AgentRequest;
import com.ilucatero.springai.chat_cs_adv.app.model.AgentResponse;
import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;
import com.ilucatero.springai.chat_cs_adv.app.model.OrderToolSet;
import com.ilucatero.springai.chat_cs_adv.app.model.ToolExecutionInfo;
import com.ilucatero.springai.chat_cs_adv.app.repository.OrderRepository;
import com.ilucatero.springai.chat_cs_adv.multiagent.cancellation.CancellationAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.knowledge.KnowledgeAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import com.ilucatero.springai.chat_cs_adv.multiagent.order.OrderAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.supervisor.AgentPlanningService;
import com.ilucatero.springai.chat_cs_adv.multiagent.supervisor.SupervisorAgent;


class AgentServiceOrchestrationTest {

    private AgentService agentService;

    private AgentPlanningService planningService;
    private OrderAgent orderAgent;
    private KnowledgeAgent knowledgeAgent;
    private CancellationAgent cancellationAgent;

    private ChatMemory chatMemory;

    @BeforeEach
    void setUp() {

        chatMemory = mock(ChatMemory.class);

        var orderRepository = mock(OrderRepository.class);
        var toolCallingManager = mock(ToolCallingManager.class);
        var orderToolSet = mock(OrderToolSet.class);
        var cancellationWorkflowService = mock(OrderCancellationWorkflowService.class);

        planningService = mock(AgentPlanningService.class);
        orderAgent = mock(OrderAgent.class);
        knowledgeAgent = mock(KnowledgeAgent.class);
        cancellationAgent = mock(CancellationAgent.class);

        // A real recorder is required by AgentService.
        var recorder = new ToolExecutionInfo.Recorder();
        when(orderToolSet.toolExecutionRecorder()).thenReturn(recorder);

        when(chatMemory.get(anyString())).thenReturn(List.of());

        // Use the real SupervisorAgent.
        var supervisorAgent = new SupervisorAgent(
                planningService,
                orderAgent,
                knowledgeAgent,
                cancellationAgent);

        agentService = new AgentService(
                chatMemory,
                orderRepository,
                toolCallingManager,
                orderToolSet,
                supervisorAgent,
                cancellationWorkflowService);
    }

    @Test
    void shouldDelegateOrderStatusRequestToOrderAgent() {

        // Given
        var request = new AgentRequest(
                "What is the status of order 123?",
                "session-order");

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(
                        new AgentTask(
                                "task-1",
                                "session-order",
                                request.message(),
                                IntentType.ORDER_STATUS,
                                "123",
                                null,
                                List.of(),
                                List.of()))));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "OrderAgent",
                        true,
                        "Order 123 is shipped.",
                        null,
                        null));

        // When
        var response = agentService.executeTask(request);

        // Then
        assertThat(response.status()).isEqualTo(AgentResponse.Status.COMPLETED);
        assertThat(response.answer()).isEqualTo("Order 123 is shipped.");

        verify(planningService).createPlan(
                eq(request.message()),
                anyList());

        verify(orderAgent).execute(argThat(task -> "123".equals(task.orderId())
                && task.intent() == IntentType.ORDER_STATUS));

        verifyNoInteractions(knowledgeAgent, cancellationAgent);
    }

    @Test
    void shouldDelegateGeneralQuestionToKnowledgeAgent() {

        // Given
        var request = new AgentRequest(
                "What is the return policy?",
                "session-knowledge");

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(
                        new AgentTask(
                                "task-1",
                                "session-knowledge",
                                request.message(),
                                IntentType.GENERAL_QUESTION,
                                null,
                                null,
                                List.of(),
                                List.of()))));

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "KnowledgeAgent",
                        true,
                        "Customers have 30 days to return products.",
                        null,
                        null));

        // When
        var response = agentService.executeTask(request);

        // Then
        assertThat(response.status()).isEqualTo(AgentResponse.Status.COMPLETED);
        assertThat(response.answer()).contains("30 days");

        verify(knowledgeAgent).execute(argThat(task -> task.intent() == IntentType.GENERAL_QUESTION
                && task.userMessage().equals(request.message())));

        verifyNoInteractions(orderAgent, cancellationAgent);
    }

    @Test
    void shouldDelegateCancellationRequestToCancellationAgent() {

        // Given
        var request = new AgentRequest(
                "Cancel order 123",
                "session-cancellation");

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(
                        new AgentTask(
                                "task-1",
                                "session-cancellation",
                                request.message(),
                                IntentType.CANCEL_ORDER,
                                "123",
                                "Customer requested cancellation",
                                List.of(),
                                List.of()))));

        when(cancellationAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "CancellationAgent",
                        true,
                        "Cancellation requires your confirmation.",
                        null,
                        null));

        // When
        var response = agentService.executeTask(request);

        // Then
        assertThat(response.status()).isEqualTo(AgentResponse.Status.COMPLETED);
        assertThat(response.answer()).contains("confirmation");

        verify(cancellationAgent).execute(argThat(task -> "123".equals(task.orderId())
                && task.intent() == IntentType.CANCEL_ORDER
                && "Customer requested cancellation".equals(task.reason())));

        verifyNoInteractions(orderAgent, knowledgeAgent);
    }

    @Test
    void shouldReturnSupervisorFailureWhenPlanningFails() {

        // Given
        var request = new AgentRequest(
                "Some request",
                "session-error");

        when(planningService.createPlan(anyString(), anyList()))
                .thenThrow(new RuntimeException("Planning unavailable"));

        // When
        var response = agentService.executeTask(request);

        // Then
        assertThat(response.status()).isEqualTo(AgentResponse.Status.FAILED);
        assertThat(response.answer()).contains("Planning unavailable");

        verifyNoInteractions(orderAgent, knowledgeAgent, cancellationAgent);
    }
}
