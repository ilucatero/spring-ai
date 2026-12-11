
package com.ilucatero.springai.chat_cs_adv.multiagent.model;

import java.util.List;

import com.ilucatero.springai.chat_cs_adv.app.model.CancellationWorkflowContext;

/**
 * Contains the complete execution data produced by the Supervisor.
 *
 * Keeps individual agent results and, when applicable,
 * the cancellation context required by AgentService.
 */
public record SupervisorExecutionData(List<AgentResult> agentResults,
        CancellationWorkflowContext cancellationWorkflowContext) {

    public SupervisorExecutionData {
        agentResults = agentResults == null
                ? List.of()
                : List.copyOf(agentResults);
    }
}
