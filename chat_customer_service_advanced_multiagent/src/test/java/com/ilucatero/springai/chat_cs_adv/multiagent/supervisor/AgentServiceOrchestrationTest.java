
package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;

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
import com.ilucatero.springai.chat_cs_adv.app.service.AgentService;
import com.ilucatero.springai.chat_cs_adv.app.service.OrderCancellationWorkflowService;
import com.ilucatero.springai.chat_cs_adv.multiagent.cancellation.CancellationAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.knowledge.KnowledgeAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import com.ilucatero.springai.chat_cs_adv.multiagent.order.OrderAgent;

class AgentServiceOrchestrationTest {

    private AgentService agentService;

    private AgentPlanningService planningService;
    private OrderAgent orderAgent;
    private KnowledgeAgent knowledgeAgent;
    private CancellationAgent cancellationAgent;
    private AgentResponseSynthesizer responseSynthesizer;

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
        responseSynthesizer = mock(AgentResponseSynthesizer.class);

        // A real recorder is required by AgentService.
        var recorder = new ToolExecutionInfo.Recorder();
        when(orderToolSet.toolExecutionRecorder()).thenReturn(recorder);

        when(chatMemory.get(anyString())).thenReturn(List.of());

        AgentPlanValidator planValidator = new AgentPlanValidator();
        var multiAgentExecutor = Executors.newFixedThreadPool(3);

        var taskExecutor = new AgentTaskExecutor(
                orderAgent,
                knowledgeAgent,
                cancellationAgent,
                multiAgentExecutor,
                Duration.ofSeconds(30));

        var resultConsolidator = new AgentResultConsolidator(responseSynthesizer);

        // Use the real SupervisorAgent.
        var supervisorAgent = new SupervisorAgent(
                planningService,
                planValidator,
                taskExecutor,
                resultConsolidator);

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

    @SuppressWarnings("null")
    @Test
    void shouldSynthesizeResponsesWhenMultipleAgentsAreExecuted() {

        // Given
        var request = new AgentRequest(
                "What is the status of order 123 and what is your return policy?",
                "session-multi-agent");

        var orderResult = new AgentResult(
                "OrderAgent",
                true,
                "Order 123 is shipped.",
                null,
                null);

        var knowledgeResult = new AgentResult(
                "KnowledgeAgent",
                true,
                "Customers have 30 days to return products.",
                null,
                null);

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(
                        new AgentTask(
                                "task-1",
                                "session-multi-agent",
                                "What is the status of order 123?",
                                IntentType.ORDER_STATUS,
                                "123",
                                null,
                                List.of(),
                                List.of()),
                        new AgentTask(
                                "task-2",
                                "session-multi-agent",
                                "What is your return policy?",
                                IntentType.GENERAL_QUESTION,
                                null,
                                null,
                                List.of(),
                                List.of()))));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(orderResult);

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(knowledgeResult);

        when(responseSynthesizer.synthesize(
                eq(request.message()),
                anyList()))
                .thenReturn(
                        "Order 123 is shipped. Customers have 30 days to return products.");

        // When
        var response = agentService.executeTask(request);

        // Then
        assertThat(response.status()).isEqualTo(AgentResponse.Status.COMPLETED);

        assertThat(response.answer())
                .contains("Order 123")
                .contains("30 days");

        verify(orderAgent).execute(any(AgentTask.class));
        verify(knowledgeAgent).execute(any(AgentTask.class));

        verify(responseSynthesizer).synthesize(
                eq(request.message()),
                argThat(results -> results.size() == 2
                        && results.stream().allMatch(AgentResult::success)));

        verifyNoInteractions(cancellationAgent);
    }

    @Test
    void shouldPassOrderResultToDependentKnowledgeAgent() {

        // Given
        var request = new AgentRequest(
                "Check order 123 and tell me if it can be cancelled.",
                "session-dependent");

        var orderResult = new AgentResult(
                "OrderAgent",
                true,
                "Order 123 has status PROCESSING.",
                null,
                null);

        var knowledgeResult = new AgentResult(
                "KnowledgeAgent",
                true,
                "Order 123 is currently PROCESSING and can be cancelled.",
                null,
                null);

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(
                        new AgentTask(
                                "task-1",
                                "session-dependent",
                                "Check the status of order 123.",
                                IntentType.ORDER_STATUS,
                                "123",
                                null,
                                List.of(),
                                List.of()),
                        new AgentTask(
                                "task-2",
                                "session-dependent",
                                "Determine whether order 123 can be cancelled.",
                                IntentType.GENERAL_QUESTION,
                                "123",
                                null,
                                List.of(),
                                List.of("task-1")))));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(orderResult);

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(knowledgeResult);

        when(responseSynthesizer.synthesize(anyString(), anyList()))
                .thenReturn(
                        "Order 123 is PROCESSING and can be cancelled.");

        // When
        var response = agentService.executeTask(request);

        // Then
        assertThat(response.status()).isEqualTo(AgentResponse.Status.COMPLETED);

        assertThat(response.answer())
                .contains("PROCESSING")
                .contains("cancelled");

        verify(orderAgent).execute(any(AgentTask.class));

        verify(knowledgeAgent).execute(argThat(task -> task.dependencyResults().size() == 1
                && task.dependencyResults().get(0).equals(orderResult)
                && task.dependsOn().contains("task-1")));

        verify(responseSynthesizer).synthesize(
                eq(request.message()),
                anyList());

        verifyNoInteractions(cancellationAgent);
    }

}
