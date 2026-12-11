
package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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

    private SupervisorAgent supervisorAgent;

    @BeforeEach
    void setUp() {
        supervisorAgent = new SupervisorAgent(
                planningService,
                orderAgent,
                knowledgeAgent,
                cancellationAgent);
    }

    @Test
    void shouldDelegateOrderStatusToOrderAgent() {

        var taskResult = new AgentResult(
                "OrderAgent", true, "Order is processing.", null, null);

        when(planningService.createPlan("Where is order 123?", List.of()))
                .thenReturn(new AgentPlan(List.of(
                        new AgentTask(
                                "session-1",
                                "Where is order 123?",
                                IntentType.ORDER_STATUS,
                                "123",
                                null))));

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
                                "session-1",
                                "What is the return policy?",
                                IntentType.GENERAL_QUESTION,
                                null,
                                null))));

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
                                "session-1",
                                "Cancel order 123",
                                IntentType.CANCEL_ORDER,
                                "123",
                                "Changed my mind"))));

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
                "session-1",
                userMessage,
                IntentType.ORDER_STATUS,
                "123",
                null);

        var knowledgeTask = new AgentTask(
                "session-1",
                userMessage,
                IntentType.GENERAL_QUESTION,
                null,
                null);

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
                                null))));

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

        // The successful agent's answer must be preserved.
        assertThat(result.response())
                .contains("Order 123 is shipped.");

        // The failed agent's error must also be visible.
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
                "session-1",
                userMessage,
                IntentType.CANCEL_ORDER,
                "123",
                "Changed my mind");

        var orderTask = new AgentTask(
                "session-1",
                userMessage,
                IntentType.ORDER_STATUS,
                "123",
                null);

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

}
