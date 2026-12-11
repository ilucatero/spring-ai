package com.ilucatero.springai.chat_cs_adv.multiagent.model;

import java.util.List;

/**
 * Represents the execution plan produced by the Supervisor.
 *
 * A plan can contain one or multiple tasks.
 */
public record AgentPlan(List<AgentTask> tasks) {

    public AgentPlan {
        tasks = tasks == null ? List.of() : List.copyOf(tasks);
    }
}
