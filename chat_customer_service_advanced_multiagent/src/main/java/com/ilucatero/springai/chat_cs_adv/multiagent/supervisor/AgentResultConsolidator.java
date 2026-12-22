package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import com.ilucatero.springai.chat_cs_adv.app.model.CancellationWorkflowContext;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.SupervisorExecutionData;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

@Component
class AgentResultConsolidator {

    private final AgentResponseSynthesizer responseSynthesizer;

    public AgentResultConsolidator(AgentResponseSynthesizer responseSynthesizer) {
        this.responseSynthesizer = responseSynthesizer;
    }

    /**
     * Combines the responses produced by multiple agents.
     */
    @SuppressWarnings("null")
    AgentResult consolidate(
            String userMessage,
            List<AgentResult> results) {

        boolean success = results.stream()
                .allMatch(AgentResult::success);

        List<AgentResult> successfulResults = results.stream()
                .filter(Objects::nonNull)
                .filter(AgentResult::success)
                .toList();

        List<AgentResult> failedResults = results.stream()
                .filter(Objects::nonNull)
                .filter(result -> !result.success())
                .toList();

        String response = synthesizeResponses(
                userMessage,
                successfulResults);

        response = appendFailures(response, failedResults);

        CancellationWorkflowContext cancellationContext = extractCancellationContext(results);

        String error = extractError(success, results);

        return new AgentResult(
                "SupervisorAgent",
                success,
                response,
                error,
                new SupervisorExecutionData(
                        results,
                        cancellationContext));
    }

    /**
     * Synthesizes successful agent responses.
     * Falls back to concatenation if synthesis fails.
     */
    @SuppressWarnings("null")
    private String synthesizeResponses(
            String userMessage,
            List<AgentResult> successfulResults) {

        if (successfulResults.size() >= 2) {
            try {
                return responseSynthesizer.synthesize(
                        userMessage,
                        successfulResults);
            } catch (Exception exception) {
                // Fall back to the original agent responses.
            }
        }

        return successfulResults.stream()
                .map(AgentResult::response)
                .filter(Objects::nonNull)
                .collect(Collectors.joining("\n\n"));
    }

    /**
     * Appends failed agent information to the final response.
     */
    private String appendFailures(
            String response,
            List<AgentResult> failedResults) {

        String failures = failedResults.stream()
                .map(result -> "Agent %s failed: %s".formatted(
                        result.agentName(),
                        result.error() == null
                                ? "Unknown error"
                                : result.error()))
                .collect(Collectors.joining("\n\n"));

        if (failures.isBlank()) {
            return response;
        }

        return response == null || response.isBlank()
                ? failures
                : response + "\n\n" + failures;
    }

    /**
     * Extracts the cancellation workflow context from successful results.
     */
    @SuppressWarnings("null")
    private CancellationWorkflowContext extractCancellationContext(
            List<AgentResult> results) {

        return results.stream()
                .filter(Objects::nonNull)
                .filter(AgentResult::success)
                .map(AgentResult::data)
                .filter(CancellationWorkflowContext.class::isInstance)
                .map(CancellationWorkflowContext.class::cast)
                .findFirst()
                .orElse(null);
    }

    /**
     * Extracts the most relevant error from failed results.
     */
    @SuppressWarnings("null")
    private String extractError(
            boolean success,
            List<AgentResult> results) {

        if (success) {
            return null;
        }

        return results.stream()
                .filter(Objects::nonNull)
                .filter(result -> !result.success())
                .map(AgentResult::error)
                .filter(Objects::nonNull)
                .filter(message -> message.contains("dependency")
                        && message.contains("failed"))
                .findFirst()
                .orElse("One or more agents failed.");
    }
}
