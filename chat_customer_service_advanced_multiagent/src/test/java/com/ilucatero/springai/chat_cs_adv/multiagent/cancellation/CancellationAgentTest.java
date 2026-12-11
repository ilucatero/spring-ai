
package com.ilucatero.springai.chat_cs_adv.multiagent.cancellation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ilucatero.springai.chat_cs_adv.app.model.CancellationWorkflowContext;
import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;
import com.ilucatero.springai.chat_cs_adv.app.model.Order;
import com.ilucatero.springai.chat_cs_adv.app.model.WorkflowStatus;
import com.ilucatero.springai.chat_cs_adv.app.service.OrderCancellationWorkflowService;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;

@ExtendWith(MockitoExtension.class)
class CancellationAgentTest {

    @Mock
    private OrderCancellationWorkflowService workflowService;

    private CancellationAgent cancellationAgent;

    @BeforeEach
    void setUp() {
        cancellationAgent = new CancellationAgent(workflowService);
    }

    @Test
    void shouldStartCancellationWorkflow() {

        var context = new CancellationWorkflowContext(
                "workflow-123",
                "123",
                Order.Status.PROCESSING,
                WorkflowStatus.WAITING_FOR_CONFIRMATION,
                "confirmation-123");

        when(workflowService.startCancellation("123", "session-1"))
                .thenReturn(context);

        var task = new AgentTask(
                "session-1",
                "I want to cancel order 123",
                IntentType.CANCEL_ORDER,
                "123",
                "Changed my mind");

        var result = cancellationAgent.execute(task);

        assertThat(result.success()).isTrue();
        assertThat(result.agentName()).isEqualTo("CancellationAgent");
        assertThat(result.data()).isEqualTo(context);
        assertThat(result.response()).contains("confirmation-123");

        verify(workflowService).startCancellation("123", "session-1");

        // Starting the workflow must never confirm the cancellation.
        verify(workflowService, never())
                .confirmCancellation(anyString(), anyBoolean());
    }

    @Test
    void shouldReturnFailureWhenOrderIdIsMissing() {

        var task = new AgentTask("session-1", "I want to cancel my order");

        var result = cancellationAgent.execute(task);

        assertThat(result.success()).isTrue();
        assertThat(result.response()).isEqualTo("Please provide the order ID you want to cancel.");
        assertThat(result.error()).isNull();

        verifyNoInteractions(workflowService);
    }

    @Test
    void shouldReturnFailureWhenWorkflowCannotBeStarted() {

        when(workflowService.startCancellation("123", "session-1"))
                .thenThrow(new IllegalStateException("Order cannot be cancelled."));

        var task = new AgentTask(
                "session-1",
                "I want to cancel order 123",
                IntentType.CANCEL_ORDER,
                "123",
                "Changed my mind");

        var result = cancellationAgent.execute(task);

        assertThat(result.success()).isTrue();
        assertThat(result.response()).isEqualTo("Order cannot be cancelled.");
        assertThat(result.error()).isNull();

        verify(workflowService).startCancellation("123", "session-1");
    }
}
