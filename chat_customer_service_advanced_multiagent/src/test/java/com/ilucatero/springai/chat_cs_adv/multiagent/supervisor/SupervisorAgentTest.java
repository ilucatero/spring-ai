package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;
import com.ilucatero.springai.chat_cs_adv.app.model.UserIntent;
import com.ilucatero.springai.chat_cs_adv.app.service.IntentService;
import com.ilucatero.springai.chat_cs_adv.multiagent.cancellation.CancellationAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.knowledge.KnowledgeAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.order.OrderAgent;

@ExtendWith(MockitoExtension.class)
class SupervisorAgentTest {

    @Mock
    private IntentService intentService;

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
                intentService,
                orderAgent,
                knowledgeAgent,
                cancellationAgent);
    }

    @Test
    void shouldDelegateOrderStatusToOrderAgent() {

        var taskResult = new AgentResult(
                "OrderAgent", true, "Order is processing.", null, null);

        when(intentService.detectIntent("Where is order 123?", List.of()))
                .thenReturn(new UserIntent(IntentType.ORDER_STATUS, "123", null));

        when(orderAgent.execute(any())).thenReturn(taskResult);

        var result = supervisorAgent.execute("session-1", "Where is order 123?");

        assertThat(result).isEqualTo(taskResult);

        verify(orderAgent).execute(argThat(task -> task.sessionId().equals("session-1")
                && task.userMessage().equals("Where is order 123?")));

        verifyNoInteractions(knowledgeAgent, cancellationAgent);
    }

    @Test
    void shouldDelegateGeneralQuestionToKnowledgeAgent() {

        var taskResult = new AgentResult(
                "KnowledgeAgent", true, "Returns are accepted within 30 days.", null, null);

        when(intentService.detectIntent("What is the return policy?", List.of()))
                .thenReturn(new UserIntent(IntentType.GENERAL_QUESTION, null, null));

        when(knowledgeAgent.execute(any())).thenReturn(taskResult);

        var result = supervisorAgent.execute("session-1", "What is the return policy?");

        assertThat(result).isEqualTo(taskResult);

        verify(knowledgeAgent).execute(any());

        verifyNoInteractions(orderAgent, cancellationAgent);
    }

    @Test
    void shouldDelegateCancellationToCancellationAgent() {

        var taskResult = new AgentResult(
                "CancellationAgent", true, "Confirmation required.", null, null);

        when(intentService.detectIntent("Cancel order 123", List.of()))
                .thenReturn(new UserIntent(IntentType.CANCEL_ORDER, "123", "Changed my mind"));

        when(cancellationAgent.execute(any())).thenReturn(taskResult);

        var result = supervisorAgent.execute("session-1", "Cancel order 123");

        assertThat(result).isEqualTo(taskResult);

        verify(cancellationAgent).execute(any());

        verifyNoInteractions(orderAgent, knowledgeAgent);
    }

    @Test
    void shouldReturnFailureWhenIntentDetectionFails() {

        when(intentService.detectIntent("Hello", List.of()))
                .thenThrow(new RuntimeException("Intent detection unavailable"));

        var result = supervisorAgent.execute("session-1", "Hello");

        assertThat(result.success()).isFalse();
        assertThat(result.agentName()).isEqualTo("SupervisorAgent");
        assertThat(result.error()).isEqualTo("Intent detection unavailable");

        verifyNoInteractions(orderAgent, knowledgeAgent, cancellationAgent);
    }
}
