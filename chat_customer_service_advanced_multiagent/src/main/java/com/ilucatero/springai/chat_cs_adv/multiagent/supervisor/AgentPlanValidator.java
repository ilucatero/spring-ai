package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@Component
class AgentPlanValidator {

    private static final int MAX_TASKS = 3;

    private record TaskKey(
            IntentType intent,
            String orderId,
            String reason) {
    }

    /**
     * Validates the execution plan before any agent is executed.
     */
    String validate(AgentPlan plan) {

        if (plan == null) {
            return "The execution plan is missing.";
        }

        if (plan.tasks().isEmpty()) {
            return "The execution plan contains no tasks.";
        }

        if (plan.tasks().size() > MAX_TASKS) {
            return "The execution plan exceeds the maximum of "
                    + MAX_TASKS + " tasks.";
        }

        Set<TaskKey> taskKeys = new HashSet<>();
        Map<String, AgentTask> tasksById = new HashMap<>();

        // First pass: validate individual tasks and their identifiers.
        for (AgentTask task : plan.tasks()) {

            if (task == null) {
                return "The execution plan contains a null task.";
            }

            if (task.intent() == null) {
                return "A task in the execution plan has no intent.";
            }

            if (task.taskId() == null || task.taskId().isBlank()) {
                return "A task in the execution plan has no taskId.";
            }

            if (tasksById.putIfAbsent(task.taskId(), task) != null) {
                return "The execution plan contains duplicate taskIds.";
            }

            TaskKey key = new TaskKey(
                    task.intent(),
                    task.orderId(),
                    task.reason());

            if (!taskKeys.add(key)) {
                return "The execution plan contains duplicate tasks.";
            }
        }

        // Second pass: validate mandatory and optional dependencies.
        for (AgentTask task : plan.tasks()) {

            Set<String> allDependencies = new HashSet<>();
            allDependencies.addAll(task.dependsOn());
            allDependencies.addAll(task.optionalDependsOn());

            if (task.dependsOn().stream()
                    .anyMatch(task.optionalDependsOn()::contains)) {
                return "A dependency cannot be both mandatory and optional.";
            }

            for (String dependencyId : allDependencies) {

                if (dependencyId == null || dependencyId.isBlank()) {
                    return "A task contains an invalid dependency reference.";
                }

                if (task.taskId().equals(dependencyId)) {
                    return "A task cannot depend on itself.";
                }

                if (!tasksById.containsKey(dependencyId)) {
                    return "A task depends on an unknown taskId: " + dependencyId;
                }
            }
        }

        // Third pass: detect circular dependencies.
        Set<String> visited = new HashSet<>();
        Set<String> currentlyVisiting = new HashSet<>();

        for (AgentTask task : plan.tasks()) {

            if (hasCircularDependency(
                    task.taskId(),
                    tasksById,
                    visited,
                    currentlyVisiting)) {

                return "The execution plan contains circular dependencies.";
            }
        }

        return null;
    }

    /**
     * Detects circular dependencies using depth-first search (DFS).
     */
    private boolean hasCircularDependency(
            String taskId,
            Map<String, AgentTask> tasksById,
            Set<String> visited,
            Set<String> currentlyVisiting) {

        if (currentlyVisiting.contains(taskId)) {
            return true;
        }

        if (visited.contains(taskId)) {
            return false;
        }

        currentlyVisiting.add(taskId);

        AgentTask task = tasksById.get(taskId);

        for (String dependencyId : task.dependsOn()) {
            if (hasCircularDependency(
                    dependencyId,
                    tasksById,
                    visited,
                    currentlyVisiting)) {
                return true;
            }
        }

        for (String dependencyId : task.optionalDependsOn()) {
            if (hasCircularDependency(
                    dependencyId,
                    tasksById,
                    visited,
                    currentlyVisiting)) {
                return true;
            }
        }

        currentlyVisiting.remove(taskId);
        visited.add(taskId);

        return false;
    }
}
