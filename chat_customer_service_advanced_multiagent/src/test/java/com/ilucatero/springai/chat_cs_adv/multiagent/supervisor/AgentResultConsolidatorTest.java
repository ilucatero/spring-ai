package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ilucatero.springai.chat_cs_adv.app.model.CancellationWorkflowContext;
import com.ilucatero.springai.chat_cs_adv.app.model.Order;
import com.ilucatero.springai.chat_cs_adv.app.model.WorkflowStatus;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.SupervisorExecutionData;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentResultConsolidatorTest {

    @Mock
    private AgentResponseSynthesizer responseSynthesizer;

    private AgentResultConsolidator consolidator;

    @BeforeEach
    void setUp() {
        consolidator = new AgentResultConsolidator(responseSynthesizer);
    }

    @Test
    void shouldConsolidateSuccessfulResults() {

        var orderResult = success(
                "OrderAgent",
                "Order 123 is shipped.");

        var knowledgeResult = success(
                "KnowledgeAgent",
                "Returns are accepted within 30 days.");

        stubResponseSynthesis();

        var result = consolidator.consolidate(
                "Check order 123 and explain the return policy.",
                List.of(orderResult, knowledgeResult));

        assertThat(result.success()).isTrue();
        assertThat(result.agentName()).isEqualTo("SupervisorAgent");
        assertThat(result.response())
                .contains("Order 123 is shipped.")
                .contains("Returns are accepted within 30 days.");
        assertThat(result.error()).isNull();

        assertThat(result.data()).isInstanceOf(SupervisorExecutionData.class);

        var executionData = (SupervisorExecutionData) result.data();

        assertThat(executionData.agentResults())
                .containsExactly(orderResult, knowledgeResult);

        assertThat(executionData.cancellationWorkflowContext()).isNull();

        verify(responseSynthesizer).synthesize(
                anyString(),
                anyList());
    }

    @Test
    void shouldPreserveSuccessfulResultWhenAnotherAgentFails() {

        var orderResult = success(
                "OrderAgent",
                "Order 123 is shipped.");

        var knowledgeResult = failure(
                "KnowledgeAgent",
                "Knowledge retrieval unavailable.");

        var result = consolidator.consolidate(
                "Check order 123 and explain the return policy.",
                List.of(orderResult, knowledgeResult));

        assertThat(result.success()).isFalse();
        assertThat(result.agentName()).isEqualTo("SupervisorAgent");

        assertThat(result.response())
                .contains("Order 123 is shipped.")
                .contains("Knowledge retrieval unavailable.");

        assertThat(result.error())
                .isEqualTo("One or more agents failed.");

        var executionData = (SupervisorExecutionData) result.data();

        assertThat(executionData.agentResults())
                .containsExactly(orderResult, knowledgeResult);
    }

    @Test
    void shouldPreserveCancellationContext() {

        var cancellationContext = new CancellationWorkflowContext(
                "workflow-123",
                "123",
                Order.Status.PROCESSING,
                WorkflowStatus.WAITING_FOR_CONFIRMATION,
                "confirmation-123");

        var cancellationResult = new AgentResult(
                "CancellationAgent",
                true,
                "Cancellation requires your confirmation.",
                null,
                cancellationContext);

        var orderResult = success(
                "OrderAgent",
                "Order 123 is processing.");

        stubResponseSynthesis();

        var result = consolidator.consolidate(
                "Cancel order 123 and check its status.",
                List.of(cancellationResult, orderResult));

        assertThat(result.success()).isTrue();

        var executionData = (SupervisorExecutionData) result.data();

        assertThat(executionData.cancellationWorkflowContext())
                .isSameAs(cancellationContext);

        assertThat(executionData.cancellationWorkflowContext().confirmationId())
                .isEqualTo("confirmation-123");
    }

    @Test
    void shouldUseSingleSuccessfulResponseWithoutSynthesis() {

        var orderResult = success(
                "OrderAgent",
                "Order 123 is shipped.");

        var result = consolidator.consolidate(
                "Check order 123.",
                List.of(orderResult));

        assertThat(result.success()).isTrue();
        assertThat(result.response())
                .isEqualTo("Order 123 is shipped.");

        assertThat(result.error()).isNull();
    }

    @Test
    void shouldReturnFailureWhenAllAgentsFail() {

        var orderResult = failure(
                "OrderAgent",
                "Order service unavailable.");

        var knowledgeResult = failure(
                "KnowledgeAgent",
                "Knowledge retrieval unavailable.");

        var result = consolidator.consolidate(
                "Check order 123 and explain the return policy.",
                List.of(orderResult, knowledgeResult));

        assertThat(result.success()).isFalse();

        assertThat(result.response())
                .contains("OrderAgent failed")
                .contains("KnowledgeAgent failed");

        assertThat(result.error())
                .isEqualTo("One or more agents failed.");
    }

    @Test
    void shouldPreserveDependencyFailureAsConsolidatedError() {

        var dependencyFailure = failure(
                "KnowledgeAgent",
                "Task 'task-2' was skipped because dependency 'task-1' failed.");

        var result = consolidator.consolidate(
                "Check order and explain the situation.",
                List.of(dependencyFailure));

        assertThat(result.success()).isFalse();

        assertThat(result.error())
                .contains("dependency")
                .contains("failed");
    }

    @Test
    void shouldFallbackToJoiningResponsesWhenSynthesisFails() {

        var orderResult = success(
                "OrderAgent",
                "Order 123 is shipped.");

        var knowledgeResult = success(
                "KnowledgeAgent",
                "Returns are accepted within 30 days.");

        when(responseSynthesizer.synthesize(anyString(), anyList()))
                .thenThrow(new RuntimeException("Synthesis unavailable"));

        var result = consolidator.consolidate(
                "Check order 123 and explain the return policy.",
                List.of(orderResult, knowledgeResult));

        assertThat(result.success()).isTrue();

        assertThat(result.response())
                .contains("Order 123 is shipped.")
                .contains("Returns are accepted within 30 days.");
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

    private AgentResult success(String agentName, String response) {
        return new AgentResult(agentName, true, response, null, null);
    }

    private AgentResult failure(String agentName, String error) {
        return new AgentResult(agentName, false, null, error, null);
    }
}
