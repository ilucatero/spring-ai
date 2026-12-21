package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ilucatero.springai.chat_cs_adv.app.model.CancellationWorkflowContext;
import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;
import com.ilucatero.springai.chat_cs_adv.app.model.Order;
import com.ilucatero.springai.chat_cs_adv.app.model.WorkflowStatus;
import com.ilucatero.springai.chat_cs_adv.multiagent.cancellation.CancellationAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.knowledge.KnowledgeAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.SupervisorExecutionData;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.TaskPriority;
import com.ilucatero.springai.chat_cs_adv.multiagent.order.OrderAgent;

@ExtendWith(MockitoExtension.class)
class SupervisorAgentTest {

    @Mock
    private AgentPlanningService planningService;
    @Mock
    private OrderAgent orderAgent;
    @Mock
    private KnowledgeAgent knowledgeAgent;
    @Mock
    private CancellationAgent cancellationAgent;
    @Mock
    private AgentResponseSynthesizer responseSynthesizer;

    private SupervisorAgent supervisorAgent;

    @BeforeEach
    void setUp() {
        supervisorAgent = new SupervisorAgent(
                planningService,
                orderAgent,
                knowledgeAgent,
                cancellationAgent,
                responseSynthesizer);
    }

    @SuppressWarnings("null")
    private void stubResponseSynthesis() {
        when(responseSynthesizer.synthesize(anyString(), anyList()))
                .thenAnswer(invocation -> {
                    List<AgentResult> results = invocation.getArgument(1);

                    return results.stream()
                            .map(AgentResult::response)
                            .filter(Objects::nonNull)
                            .collect(Collectors.joining("\n\n"));
                });
    }

    @Test
    void shouldDelegateOrderStatusToOrderAgent() {

        var taskResult = new AgentResult(
                "OrderAgent", true, "Order is processing.", null, null);

        when(planningService.createPlan("Where is order 123?", List.of()))
                .thenReturn(new AgentPlan(List.of(
                        new AgentTask(
                                "task-1",
                                "session-1",
                                "Where is order 123?",
                                IntentType.ORDER_STATUS,
                                "123",
                                null,
                                List.of(),
                                List.of()))));

        when(orderAgent.execute(any())).thenReturn(taskResult);

        var result = supervisorAgent.execute("session-1", "Where is order 123?");

        assertThat(result).isEqualTo(taskResult);

        verify(orderAgent).execute(argThat(task -> task.sessionId().equals("session-1")
                && task.userMessage().equals("Where is order 123?")
                && task.orderId().equals("123")
                && task.intent() == IntentType.ORDER_STATUS));

        verifyNoInteractions(knowledgeAgent, cancellationAgent);
    }

    @Test
    void shouldDelegateGeneralQuestionToKnowledgeAgent() {

        var taskResult = new AgentResult(
                "KnowledgeAgent", true, "Returns are accepted within 30 days.", null, null);

        when(planningService.createPlan("What is the return policy?", List.of()))
                .thenReturn(new AgentPlan(List.of(
                        new AgentTask(
                                "task-1",
                                "session-1",
                                "What is the return policy?",
                                IntentType.GENERAL_QUESTION,
                                null,
                                null,
                                List.of(),
                                List.of()))));

        when(knowledgeAgent.execute(any())).thenReturn(taskResult);

        var result = supervisorAgent.execute("session-1", "What is the return policy?");

        assertThat(result).isEqualTo(taskResult);

        verify(knowledgeAgent).execute(argThat(task -> task.intent() == IntentType.GENERAL_QUESTION
                && task.userMessage().equals("What is the return policy?")));

        verifyNoInteractions(orderAgent, cancellationAgent);
    }

    @Test
    void shouldDelegateCancellationToCancellationAgent() {

        var taskResult = new AgentResult(
                "CancellationAgent", true, "Confirmation required.", null, null);

        when(planningService.createPlan("Cancel order 123", List.of()))
                .thenReturn(new AgentPlan(List.of(
                        new AgentTask(
                                "task-1",
                                "session-1",
                                "Cancel order 123",
                                IntentType.CANCEL_ORDER,
                                "123",
                                "Changed my mind",
                                List.of(),
                                List.of()))));

        when(cancellationAgent.execute(any())).thenReturn(taskResult);

        var result = supervisorAgent.execute("session-1", "Cancel order 123");

        assertThat(result).isEqualTo(taskResult);

        verify(cancellationAgent).execute(argThat(task -> task.orderId().equals("123")
                && task.intent() == IntentType.CANCEL_ORDER
                && task.reason().equals("Changed my mind")));

        verifyNoInteractions(orderAgent, knowledgeAgent);
    }

    @Test
    void shouldReturnFailureWhenPlanningFails() {

        when(planningService.createPlan("Hello", List.of()))
                .thenThrow(new RuntimeException("Planning unavailable"));

        var result = supervisorAgent.execute("session-1", "Hello");

        assertThat(result.success()).isFalse();

        verifyNoInteractions(orderAgent, knowledgeAgent, cancellationAgent);
    }

    @Test
    void shouldExecuteMultipleAgentsForCombinedRequest() {

        // Given
        var userMessage = "What is the status of order 123 and what is your return policy?";

        var orderTask = new AgentTask(
                "task-1",
                "session-1",
                "Tell me the status of order 123.",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                List.of());

        var knowledgeTask = new AgentTask(
                "task-2",
                "session-1",
                "Explain your return policy.",
                IntentType.GENERAL_QUESTION,
                null,
                null,
                List.of(),
                List.of());

        when(planningService.createPlan(eq(userMessage), anyList()))
                .thenReturn(new AgentPlan(List.of(orderTask, knowledgeTask)));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "OrderAgent",
                        true,
                        "Order 123 is shipped.",
                        null,
                        null));

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "KnowledgeAgent",
                        true,
                        "Customers have 30 days to return products.",
                        null,
                        null));

        stubResponseSynthesis();

        // When
        var result = supervisorAgent.execute("session-1", userMessage);

        // Then
        assertThat(result.success()).isTrue();
        assertThat(result.agentName()).isEqualTo("SupervisorAgent");

        assertThat(result.response())
                .contains("Order 123 is shipped.")
                .contains("Customers have 30 days to return products.");

        assertThat(result.data()).isInstanceOf(SupervisorExecutionData.class);

        var executionData = (SupervisorExecutionData) result.data();

        assertThat(executionData.agentResults()).hasSize(2);
        assertThat(executionData.cancellationWorkflowContext()).isNull();

        verify(orderAgent).execute(argThat(task -> task.intent() == IntentType.ORDER_STATUS
                && "123".equals(task.orderId())));

        verify(knowledgeAgent).execute(argThat(task -> task.intent() == IntentType.GENERAL_QUESTION));

        verifyNoInteractions(cancellationAgent);
    }

    @Test
    void shouldPreserveSuccessfulResultWhenAnotherAgentFails() {

        // Given
        var userMessage = "What is the status of order 123 and what is your return policy?";

        when(planningService.createPlan(eq(userMessage), anyList()))
                .thenReturn(new AgentPlan(List.of(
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
                                "Explain the return policy.",
                                IntentType.GENERAL_QUESTION,
                                null,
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

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "KnowledgeAgent",
                        false,
                        null,
                        "Knowledge retrieval unavailable.",
                        null));

        // When
        var result = supervisorAgent.execute("session-1", userMessage);

        // Then
        assertThat(result.success()).isFalse();
        assertThat(result.agentName()).isEqualTo("SupervisorAgent");

        assertThat(result.response())
                .contains("Order 123 is shipped.");

        assertThat(result.response())
                .contains("Knowledge retrieval unavailable.");

        assertThat(result.error())
                .isEqualTo("One or more agents failed.");

        verify(orderAgent).execute(any(AgentTask.class));
        verify(knowledgeAgent).execute(any(AgentTask.class));

        verifyNoInteractions(cancellationAgent);
    }

    @Test
    void shouldPreserveCancellationContextInMultiAgentExecution() {

        // Given
        var userMessage = "Cancel order 123 and check its status.";

        var cancellationTask = new AgentTask(
                "task-1",
                "session-1",
                "Cancel order 123.",
                IntentType.CANCEL_ORDER,
                "123",
                "Changed my mind",
                List.of(),
                List.of());

        var orderTask = new AgentTask(
                "task-2",
                "session-1",
                "Check the status of order 123.",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                List.of());

        var cancellationContext = new CancellationWorkflowContext(
                "workflow-123",
                "123",
                Order.Status.PROCESSING,
                WorkflowStatus.WAITING_FOR_CONFIRMATION,
                "confirmation-123");

        when(planningService.createPlan(eq(userMessage), anyList()))
                .thenReturn(new AgentPlan(List.of(cancellationTask, orderTask)));

        when(cancellationAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "CancellationAgent",
                        true,
                        "Cancellation requires your confirmation.",
                        null,
                        cancellationContext));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "OrderAgent",
                        true,
                        "Order 123 is processing.",
                        null,
                        null));

        stubResponseSynthesis();

        // When
        var result = supervisorAgent.execute("session-1", userMessage);

        // Then
        assertThat(result.success()).isTrue();
        assertThat(result.agentName()).isEqualTo("SupervisorAgent");

        assertThat(result.response())
                .contains("Cancellation requires your confirmation.")
                .contains("Order 123 is processing.");

        assertThat(result.data()).isInstanceOf(SupervisorExecutionData.class);

        var executionData = (SupervisorExecutionData) result.data();

        assertThat(executionData.agentResults()).hasSize(2);

        assertThat(executionData.cancellationWorkflowContext())
                .isSameAs(cancellationContext);

        assertThat(executionData.cancellationWorkflowContext().confirmationId())
                .isEqualTo("confirmation-123");

        verify(cancellationAgent).execute(any(AgentTask.class));
        verify(orderAgent).execute(any(AgentTask.class));

        verifyNoInteractions(knowledgeAgent);
    }

    @Test
    void shouldRejectPlanWithoutTasks() {

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of()));

        AgentResult result = supervisorAgent.execute("Hello", "session-1", List.of());

        assertFalse(result.success());
        assertTrue(result.error().contains("no tasks"));

        verifyNoInteractions(orderAgent, knowledgeAgent, cancellationAgent);
    }

    @Test
    void shouldRejectPlanWithTooManyTasks() {

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(
                        new AgentTask("task-1", "session-1", "Question 1",
                                IntentType.ORDER_STATUS, "123", null, List.of(), List.of()),

                        new AgentTask("task-2", "session-1", "Question 2",
                                IntentType.ORDER_STATUS, "456", null, List.of(), List.of()),

                        new AgentTask("task-3", "session-1", "Question 3",
                                IntentType.GENERAL_QUESTION, null, null, List.of(), List.of()),

                        new AgentTask("task-4", "session-1", "Question 4",
                                IntentType.CANCEL_ORDER, "789", null, List.of(), List.of()))));

        AgentResult result = supervisorAgent.execute("Several questions", "session-1", List.of());

        assertFalse(result.success());
        assertTrue(result.error().contains("maximum"));

        verifyNoInteractions(orderAgent, knowledgeAgent, cancellationAgent);
    }

    @Test
    void shouldRejectPlanWithDuplicateTasks() {

        AgentTask task1 = new AgentTask(
                "task-1",
                "session-1",
                "Check order 123",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                List.of());

        AgentTask task2 = new AgentTask(
                "task-2",
                "session-1",
                "Check order 123 again",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                List.of());

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(task1, task2)));

        AgentResult result = supervisorAgent.execute("Check order 123", "session-1", List.of());

        assertFalse(result.success());
        assertTrue(result.error().contains("duplicate"));

        verifyNoInteractions(orderAgent, knowledgeAgent, cancellationAgent);
    }

    @Test
    void shouldSendSpecificMessageToEachAgent() {

        // Given
        String orderQuestion = "Tell me the status of order 123.";
        String policyQuestion = "Explain your return policy.";

        AgentPlan plan = new AgentPlan(List.of(
                new AgentTask(
                        "task-1",
                        "session-1",
                        orderQuestion,
                        IntentType.ORDER_STATUS,
                        "123",
                        null,
                        List.of(),
                        List.of()),
                new AgentTask(
                        "task-2",
                        "session-1",
                        policyQuestion,
                        IntentType.GENERAL_QUESTION,
                        null,
                        null,
                        List.of(),
                        List.of())));

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(plan);

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "OrderAgent", true, "Order is processing.", null, null));

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "KnowledgeAgent", true, "Returns are accepted within 30 days.", null, null));

        stubResponseSynthesis();

        // When
        AgentResult result = supervisorAgent.execute(
                "Tell me status of order 123 and explain your return policy.",
                "session-1",
                List.of());

        // Then
        assertTrue(result.success());

        ArgumentCaptor<AgentTask> orderCaptor = ArgumentCaptor.forClass(AgentTask.class);
        ArgumentCaptor<AgentTask> knowledgeCaptor = ArgumentCaptor.forClass(AgentTask.class);

        verify(orderAgent).execute(orderCaptor.capture());
        verify(knowledgeAgent).execute(knowledgeCaptor.capture());

        assertEquals(orderQuestion, orderCaptor.getValue().userMessage());
        assertEquals(policyQuestion, knowledgeCaptor.getValue().userMessage());
    }

    @Test
    void shouldRejectPlanWithDuplicateTaskIds() {

        var task1 = new AgentTask(
                "task-1", "session-1", "Check order 123.",
                IntentType.ORDER_STATUS, "123", null,
                List.of(), List.of());

        var task2 = new AgentTask(
                "task-1", "session-1", "Explain return policy.",
                IntentType.GENERAL_QUESTION, null, null,
                List.of(), List.of());

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(task1, task2)));

        var result = supervisorAgent.execute(
                "Check order 123 and explain return policy.",
                "session-1",
                List.of());

        assertFalse(result.success());
        assertTrue(result.error().contains("duplicate taskIds"));

        verifyNoInteractions(orderAgent, knowledgeAgent, cancellationAgent);
    }

    @Test
    void shouldRejectPlanWithUnknownDependency() {

        // Given
        var task = new AgentTask(
                "task-1",
                "session-1",
                "Explain whether order 123 can be cancelled.",
                IntentType.GENERAL_QUESTION,
                "123",
                null,
                List.of(),
                List.of("unknown-task"));

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(task)));

        // When
        var result = supervisorAgent.execute(
                "Can order 123 be cancelled?",
                "session-1",
                List.of());

        // Then
        assertThat(result).isNotNull();
        assertThat(result.success()).isFalse();
        assertThat(result.error()).isNotBlank();

        verifyNoInteractions(orderAgent, knowledgeAgent, cancellationAgent);
        verifyNoInteractions(responseSynthesizer);
    }

    @Test
    void shouldRejectTaskDependingOnItself() {

        var task = new AgentTask(
                "task-1", "session-1", "Check order 123.",
                IntentType.ORDER_STATUS, "123", null,
                List.of(), List.of("task-1"));

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(task)));

        var result = supervisorAgent.execute(
                "Check order 123.",
                "session-1",
                List.of());

        assertFalse(result.success());
        assertTrue(result.error().contains("cannot depend on itself"));

        verifyNoInteractions(orderAgent, knowledgeAgent, cancellationAgent);
    }

    @Test
    void shouldRejectPlanWithCircularDependencies() {

        var task1 = new AgentTask(
                "task-1", "session-1", "Check order 123.",
                IntentType.ORDER_STATUS, "123", null,
                List.of(), List.of("task-2"));

        var task2 = new AgentTask(
                "task-2", "session-1", "Explain cancellation possibilities.",
                IntentType.GENERAL_QUESTION, "123", null,
                List.of(), List.of("task-1"));

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(task1, task2)));

        var result = supervisorAgent.execute(
                "Check order 123 and explain cancellation possibilities.",
                "session-1",
                List.of());

        assertFalse(result.success());
        assertTrue(result.error().contains("circular dependencies"));

        verifyNoInteractions(orderAgent, knowledgeAgent, cancellationAgent);
    }

    @Test
    void shouldExecuteDependencyBeforeDependentTask() {

        // Given
        var dependencyTask = new AgentTask(
                "task-1",
                "session-dependency",
                "What is the status of order 123?",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                List.of());

        var dependentTask = new AgentTask(
                "task-2",
                "session-dependency",
                "Based on the order status, explain the situation.",
                IntentType.GENERAL_QUESTION,
                null,
                null,
                List.of(),
                List.of("task-1"));

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(dependentTask, dependencyTask)));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "OrderAgent",
                        true,
                        "Order 123 is shipped.",
                        null,
                        null));

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "KnowledgeAgent",
                        true,
                        "The order has already been shipped.",
                        null,
                        null));

        stubResponseSynthesis();

        // When
        supervisorAgent.execute(
                "session-dependency",
                "Check order 123 and explain its situation.",
                List.of());

        // Then
        InOrder inOrder = inOrder(orderAgent, knowledgeAgent);

        inOrder.verify(orderAgent).execute(any(AgentTask.class));
        inOrder.verify(knowledgeAgent).execute(any(AgentTask.class));
    }

    @Test
    void shouldPassDependencyResultsToDependentTask() {

        // Given
        var dependencyTask = new AgentTask(
                "task-1",
                "session-dependency",
                "What is the status of order 123?",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                List.of());

        var dependentTask = new AgentTask(
                "task-2",
                "session-dependency",
                "Explain the current order situation.",
                IntentType.GENERAL_QUESTION,
                null,
                null,
                List.of(),
                List.of("task-1"));

        var orderResult = new AgentResult(
                "OrderAgent",
                true,
                "Order 123 is shipped.",
                null,
                null);

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(dependentTask, dependencyTask)));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(orderResult);

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenAnswer(invocation -> {

                    AgentTask receivedTask = invocation.getArgument(0);

                    assertThat(receivedTask.dependencyResults())
                            .containsExactly(orderResult);

                    return new AgentResult(
                            "KnowledgeAgent",
                            true,
                            "Order 123 has already been shipped.",
                            null,
                            null);
                });

        stubResponseSynthesis();

        // When
        var result = supervisorAgent.execute(
                "session-dependency",
                "Check order 123 and explain its situation.",
                List.of());

        // Then
        assertThat(result.success()).isTrue();

        verify(orderAgent).execute(any(AgentTask.class));
        verify(knowledgeAgent).execute(any(AgentTask.class));
    }

    @Test
    void shouldSkipTaskWhenDependencyFails() {

        // Given
        var orderTask = new AgentTask(
                "task-1",
                "session-1",
                "Check order 123",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                List.of(),
                List.of());

        var knowledgeTask = new AgentTask(
                "task-2",
                "session-1",
                "Explain the order situation",
                IntentType.GENERAL_QUESTION,
                null,
                null,
                List.of(),
                List.of("task-1"),
                List.of());

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(orderTask, knowledgeTask)));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "OrderAgent",
                        false,
                        null,
                        "Order service unavailable",
                        null));

        // When
        AgentResult result = supervisorAgent.execute(
                "session-1",
                "Check order 123 and explain the situation",
                List.of());

        // Then
        verify(orderAgent).execute(any(AgentTask.class));
        verifyNoInteractions(knowledgeAgent);

        assertThat(result.success()).isFalse();
        assertThat(result.error()).contains("dependency");
        assertThat(result.error()).contains("failed");
    }

    @Test
    void shouldRejectNullPlan() {

        // Given
        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(null);

        // When
        var result = supervisorAgent.execute(
                "Check order 123.",
                "session-1",
                List.of());

        // Then
        assertThat(result).isNotNull();
        assertThat(result.success()).isFalse();
        assertThat(result.error()).isNotBlank();

        verifyNoInteractions(orderAgent, knowledgeAgent, cancellationAgent);
        verifyNoInteractions(responseSynthesizer);
    }

    @Test
    void shouldContinueIndependentTasksWhenAnAgentThrowsException() {

        // Given
        var orderTask = new AgentTask(
                "task-1",
                "session-1",
                "Check order 123.",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                List.of());

        var knowledgeTask = new AgentTask(
                "task-2",
                "session-1",
                "Explain the return policy.",
                IntentType.GENERAL_QUESTION,
                null,
                null,
                List.of(),
                List.of());

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(orderTask, knowledgeTask)));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenThrow(new RuntimeException("Unexpected order service failure"));

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "KnowledgeAgent",
                        true,
                        "The return period is 30 calendar days.",
                        null,
                        null));

        // When
        var result = supervisorAgent.execute(
                "Check order 123 and explain the return policy.",
                "session-1",
                List.of());

        // Then
        assertThat(result).isNotNull();
        assertThat(result.success()).isFalse();
        assertThat(result.response())
                .contains("The return period is 30 calendar days.");

        assertThat(result.response())
                .contains("Unexpected order service failure");

        verify(orderAgent).execute(any(AgentTask.class));
        verify(knowledgeAgent).execute(any(AgentTask.class));
    }

    @Test
    void shouldExecuteTaskWhenOptionalDependencyFails() {

        // Given
        var orderTask = new AgentTask(
                "task-1",
                "session-1",
                "Check order 123.",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                List.of());

        var knowledgeTask = new AgentTask(
                "task-2",
                "session-1",
                "Explain the return policy.",
                IntentType.GENERAL_QUESTION,
                null,
                null,
                List.of(),
                List.of(),
                List.of("task-1"),
                List.of());

        var orderFailure = new AgentResult(
                "OrderAgent",
                false,
                null,
                "Order service unavailable.",
                null);

        var knowledgeSuccess = new AgentResult(
                "KnowledgeAgent",
                true,
                "The return period is 30 calendar days.",
                null,
                null);

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(orderTask, knowledgeTask)));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(orderFailure);

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(knowledgeSuccess);

        // When
        var result = supervisorAgent.execute(
                "session-1",
                "Check order 123 and explain the return policy.",
                List.of());

        // Then
        assertThat(result).isNotNull();
        assertThat(result.success()).isFalse();
        assertThat(result.response())
                .contains("The return period is 30 calendar days.");

        ArgumentCaptor<AgentTask> taskCaptor = ArgumentCaptor.forClass(AgentTask.class);

        verify(knowledgeAgent).execute(taskCaptor.capture());

        AgentTask executedTask = taskCaptor.getValue();

        assertThat(executedTask.dependencyResults())
                .containsExactly(orderFailure);

        assertThat(executedTask.optionalDependsOn())
                .containsExactly("task-1");
    }

    @Test
    void shouldPassSuccessfulOptionalDependencyResultToDependentTask() {

        // Given
        var orderTask = new AgentTask(
                "task-1",
                "session-1",
                "Check order 123.",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                List.of());

        var knowledgeTask = new AgentTask(
                "task-2",
                "session-1",
                "Explain the return policy.",
                IntentType.GENERAL_QUESTION,
                null,
                null,
                List.of(),
                List.of(),
                List.of("task-1"),
                List.of());

        var orderSuccess = new AgentResult(
                "OrderAgent",
                true,
                "Order 123 is shipped.",
                null,
                null);

        var knowledgeSuccess = new AgentResult(
                "KnowledgeAgent",
                true,
                "The return period is 30 calendar days.",
                null,
                null);

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(orderTask, knowledgeTask)));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(orderSuccess);

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(knowledgeSuccess);

        stubResponseSynthesis();

        // When
        var result = supervisorAgent.execute(
                "session-1",
                "Check order 123 and explain the return policy.",
                List.of());

        // Then
        assertThat(result).isNotNull();
        assertThat(result.success()).isTrue();

        ArgumentCaptor<AgentTask> taskCaptor = ArgumentCaptor.forClass(AgentTask.class);

        verify(knowledgeAgent).execute(taskCaptor.capture());

        AgentTask executedTask = taskCaptor.getValue();

        assertThat(executedTask.dependencyResults())
                .containsExactly(orderSuccess);

        assertThat(executedTask.optionalDependsOn())
                .containsExactly("task-1");
    }

    @Test
    void shouldExecuteHighPriorityTaskBeforeLowPriorityTask() {

        // Given
        AgentTask lowPriorityTask = new AgentTask(
                "task-1", "session-1", "Check order 123",
                IntentType.ORDER_STATUS, "123", null,
                List.of(), List.of(), List.of(), List.of(),
                TaskPriority.LOW);

        AgentTask highPriorityTask = new AgentTask(
                "task-2", "session-1", "Check return policy",
                IntentType.GENERAL_QUESTION, null, null,
                List.of(), List.of(), List.of(), List.of(),
                TaskPriority.HIGH);

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(
                        lowPriorityTask,
                        highPriorityTask)));

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "KnowledgeAgent", true, "Policy answer", null, null));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "OrderAgent", true, "Order answer", null, null));

        // When
        supervisorAgent.execute("session-1", "Check order and policy", List.of());

        // Then
        InOrder inOrder = inOrder(knowledgeAgent, orderAgent);

        inOrder.verify(knowledgeAgent).execute(any(AgentTask.class));
        inOrder.verify(orderAgent).execute(any(AgentTask.class));
    }

    @Test
    void shouldExecuteDependencyBeforeHighPriorityDependentTask() {

        // Given
        AgentTask lowPriorityTask = new AgentTask(
                "task-1", "session-1", "Check order 123",
                IntentType.ORDER_STATUS, "123", null,
                List.of(), List.of(), List.of(), List.of(),
                TaskPriority.LOW);

        AgentTask highPriorityTask = new AgentTask(
                "task-2", "session-1", "Explain the order status",
                IntentType.GENERAL_QUESTION, null, null,
                List.of(), List.of("task-1"), List.of(), List.of(),
                TaskPriority.HIGH);

        when(planningService.createPlan(anyString(), anyList()))
                .thenReturn(new AgentPlan(List.of(
                        highPriorityTask,
                        lowPriorityTask)));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "OrderAgent", true, "Order answer", null, null));

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(new AgentResult(
                        "KnowledgeAgent", true, "Knowledge answer", null, null));

        // When
        supervisorAgent.execute("session-1", "Explain order 123", List.of());

        // Then
        InOrder inOrder = inOrder(orderAgent, knowledgeAgent);

        inOrder.verify(orderAgent).execute(any(AgentTask.class));
        inOrder.verify(knowledgeAgent).execute(any(AgentTask.class));
    }

}
