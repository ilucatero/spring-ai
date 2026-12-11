
package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import java.util.ArrayList;
import java.util.List;

import org.springframework.ai.chat.messages.Message;
import org.springframework.stereotype.Component;

import com.ilucatero.springai.chat_cs_adv.app.model.CancellationWorkflowContext;
import com.ilucatero.springai.chat_cs_adv.multiagent.cancellation.CancellationAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.knowledge.KnowledgeAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.SupervisorExecutionData;
import com.ilucatero.springai.chat_cs_adv.multiagent.order.OrderAgent;

@Component
public class SupervisorAgent {

    private final AgentPlanningService planningService;
    private final OrderAgent orderAgent;
    private final KnowledgeAgent knowledgeAgent;
    private final CancellationAgent cancellationAgent;

    public SupervisorAgent(
            AgentPlanningService planningService,
            OrderAgent orderAgent,
            KnowledgeAgent knowledgeAgent,
            CancellationAgent cancellationAgent) {

        this.planningService = planningService;
        this.orderAgent = orderAgent;
        this.knowledgeAgent = knowledgeAgent;
        this.cancellationAgent = cancellationAgent;
    }

    /**
     * Executes a user request without conversation history.
     */
    public AgentResult execute(String sessionId, String userMessage) {
        return execute(sessionId, userMessage, List.of());
    }

    /**
     * Creates an execution plan and delegates each task
     * to its corresponding specialized agent.
     */
    public AgentResult execute(
            String sessionId,
            String userMessage,
            List<Message> conversationHistory) {

        try {
            List<Message> history = conversationHistory == null
                    ? List.of()
                    : List.copyOf(conversationHistory);

            // 1. Ask the planning service to identify all required tasks.
            AgentPlan plan = planningService.createPlan(userMessage, history);

            if (plan == null || plan.tasks().isEmpty()) {
                return new AgentResult(
                        "SupervisorAgent",
                        false,
                        null,
                        "No execution plan could be created.",
                        null);
            }

            // 2. Execute each task sequentially.
            List<AgentResult> results = new ArrayList<>();
            for (AgentTask plannedTask : plan.tasks()) {

                // Rebuild the task with the actual request context.
                AgentTask task = new AgentTask(
                        sessionId,
                        userMessage,
                        plannedTask.intent(),
                        plannedTask.orderId(),
                        plannedTask.reason(),
                        history);

                AgentResult result = executeTask(task);

                results.add(result);
            }

            // 3. Preserve the original result for a single-agent request.
            if (results.size() == 1) {
                return results.get(0);
            }

            // 4. Consolidate the results of multiple agents.
            return consolidateResults(results);

        } catch (Exception exception) {
            return new AgentResult(
                    "SupervisorAgent",
                    false,
                    null,
                    exception.getMessage(),
                    null);
        }
    }

    /**
     * Delegates a task to the appropriate specialized agent.
     */
    private AgentResult executeTask(AgentTask task) {

        if (task.intent() == null) {
            return new AgentResult(
                    "SupervisorAgent",
                    false,
                    null,
                    "The execution plan contains a task without an intent.",
                    null);
        }

        return switch (task.intent()) {
            case ORDER_STATUS -> orderAgent.execute(task);
            case GENERAL_QUESTION -> knowledgeAgent.execute(task);
            case CANCEL_ORDER -> cancellationAgent.execute(task);
        };
    }

    /**
     * Combines the responses produced by multiple agents.
     */
    @SuppressWarnings("null")
    private AgentResult consolidateResults(List<AgentResult> results) {

        String response = results.stream()
                .map(result -> {
                    if (result.success()) {
                        return result.response();
                    }

                    return "An error occurred with "
                            + result.agentName()
                            + ": "
                            + result.error();
                })
                .filter(value -> value != null && !value.isBlank())
                .reduce((first, second) -> first + "\n\n" + second)
                .orElse("No response could be generated.");

        boolean success = results.stream().allMatch(AgentResult::success);

        var cancellationContext = results.stream()
                .filter(AgentResult::success)
                .map(AgentResult::data)
                .filter(CancellationWorkflowContext.class::isInstance)
                .map(CancellationWorkflowContext.class::cast)
                .findFirst()
                .orElse(null);

        return new AgentResult(
                "SupervisorAgent",
                success,
                response,
                success ? null : "One or more agents failed.",
                new SupervisorExecutionData(results, cancellationContext));
    }
}
