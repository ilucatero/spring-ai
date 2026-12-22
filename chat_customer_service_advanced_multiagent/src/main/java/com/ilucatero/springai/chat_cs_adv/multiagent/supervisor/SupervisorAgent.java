package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import java.util.List;
import org.springframework.ai.chat.messages.Message;
import org.springframework.stereotype.Component;

import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;

@Component
public class SupervisorAgent {

    private final AgentPlanningService planningService;

    private final AgentResultConsolidator resultConsolidator;
    private final AgentPlanValidator planValidator;
    private final AgentTaskExecutor taskExecutor;

    SupervisorAgent(
            AgentPlanningService planningService,
            AgentPlanValidator planValidator,
            AgentTaskExecutor taskExecutor,
            AgentResultConsolidator resultConsolidator) {

        this.planningService = planningService;
        this.planValidator = planValidator;
        this.taskExecutor = taskExecutor;
        this.resultConsolidator = resultConsolidator;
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
    public AgentResult execute(String sessionId, String userMessage, List<Message> conversationHistory) {
        try {
            List<Message> history = conversationHistory == null
                    ? List.of()
                    : List.copyOf(conversationHistory);

            // 1. Create the execution plan.
            AgentPlan plan = planningService.createPlan(userMessage, history);

            // 2. Validate the plan before executing any task.
            String validationError = planValidator.validate(plan);

            if (validationError != null) {
                return new AgentResult(
                        "SupervisorAgent",
                        false,
                        null,
                        validationError,
                        null);
            }

            // 3. Execute all planned tasks.
            List<AgentResult> results = taskExecutor.execute(
                    sessionId,
                    userMessage,
                    history,
                    plan.tasks());

            // 4. Preserve the original result for a single-agent request.
            if (results.size() == 1) {
                return results.get(0);
            }

            // 5. Consolidate multiple agent results.
            return resultConsolidator.consolidate(userMessage, results);

        } catch (Exception exception) {
            return new AgentResult(
                    "SupervisorAgent",
                    false,
                    null,
                    exception.getMessage(),
                    null);
        }
    }

}
