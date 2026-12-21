
package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.ai.chat.messages.Message;
import org.springframework.stereotype.Component;

import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;

import com.ilucatero.springai.chat_cs_adv.app.model.CancellationWorkflowContext;
import com.ilucatero.springai.chat_cs_adv.multiagent.cancellation.CancellationAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.knowledge.KnowledgeAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.SupervisorExecutionData;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.TaskPriority;
import com.ilucatero.springai.chat_cs_adv.multiagent.order.OrderAgent;

@Component
public class SupervisorAgent {

    private final AgentPlanningService planningService;
    private final OrderAgent orderAgent;
    private final KnowledgeAgent knowledgeAgent;
    private final CancellationAgent cancellationAgent;
    private final AgentResponseSynthesizer responseSynthesizer;

    private static final int MAX_TASKS = 3;

    private record TaskKey(
            IntentType intent,
            String orderId,
            String reason) {
    }

    public SupervisorAgent(
            AgentPlanningService planningService,
            OrderAgent orderAgent,
            KnowledgeAgent knowledgeAgent,
            CancellationAgent cancellationAgent,
            AgentResponseSynthesizer responseSynthesizer) {

        this.planningService = planningService;
        this.orderAgent = orderAgent;
        this.knowledgeAgent = knowledgeAgent;
        this.cancellationAgent = cancellationAgent;
        this.responseSynthesizer = responseSynthesizer;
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

            // 1. Ask the planning service to identify all required tasks.
            AgentPlan plan = planningService.createPlan(userMessage, history);

            String validationError = validatePlan(plan);
            if (validationError != null) {
                return new AgentResult(
                        "SupervisorAgent",
                        false,
                        null,
                        validationError,
                        null);
            }

            // 2. Order tasks according to their dependencies.
            List<AgentTask> orderedTasks = orderTasksByDependencies(plan.tasks());

            // 3. Store the results of executed tasks, indexed by taskId.
            Map<String, AgentResult> resultsByTaskId = new HashMap<>();
            List<AgentResult> results = new ArrayList<>();

            // 4. Execute tasks in dependency order.
            for (AgentTask plannedTask : orderedTasks) {

                String taskMessage = plannedTask.userMessage();

                if (taskMessage == null || taskMessage.isBlank()) {
                    taskMessage = userMessage;
                }

                // Collect mandatory and optional dependency results.
                List<String> allDependencyIds = new ArrayList<>();
                allDependencyIds.addAll(plannedTask.dependsOn());
                allDependencyIds.addAll(plannedTask.optionalDependsOn());

                List<AgentResult> dependencyResults = allDependencyIds.stream()
                        .map(resultsByTaskId::get)
                        .filter(Objects::nonNull)
                        .toList();

                // Only mandatory dependencies can prevent task execution.
                Optional<AgentResult> failedDependency = plannedTask.dependsOn()
                        .stream()
                        .map(resultsByTaskId::get)
                        .filter(Objects::nonNull)
                        .filter(result -> !result.success())
                        .findFirst();

                AgentResult result;

                if (failedDependency.isPresent()) {

                    AgentResult dependency = failedDependency.get();

                    result = new AgentResult(
                            "SupervisorAgent",
                            false,
                            null,
                            "Task '%s' was skipped because dependency '%s' failed: %s"
                                    .formatted(
                                            plannedTask.taskId(),
                                            dependency.agentName(),
                                            dependency.error()),
                            null);

                } else {

                    AgentTask task = new AgentTask(
                            plannedTask.taskId(),
                            sessionId,
                            taskMessage,
                            plannedTask.intent(),
                            plannedTask.orderId(),
                            plannedTask.reason(),
                            history,
                            plannedTask.dependsOn(),
                            plannedTask.optionalDependsOn(),
                            dependencyResults);

                    try {
                        result = executeTask(task);
                    } catch (Exception exception) {
                        result = new AgentResult(
                                getAgentName(task.intent()),
                                false,
                                null,
                                exception.getMessage() == null
                                        ? exception.getClass().getSimpleName()
                                        : exception.getMessage(),
                                null);
                    }
                }

                resultsByTaskId.put(plannedTask.taskId(), result);
                results.add(result);
            }

            // 4. Preserve the original result for a single-agent request.
            if (results.size() == 1) {
                return results.get(0);
            }

            // 5. Consolidate the results of multiple agents.
            return consolidateResults(userMessage, results);

        } catch (Exception exception) {
            return new AgentResult(
                    "SupervisorAgent",
                    false,
                    null,
                    exception.getMessage(),
                    null);
        }
    }

    private String getAgentName(IntentType intent) {
        return switch (intent) {
            case ORDER_STATUS -> "OrderAgent";
            case GENERAL_QUESTION -> "KnowledgeAgent";
            case CANCEL_ORDER -> "CancellationAgent";
        };
    }

    /**
     * Validates the execution plan before any agent is executed.
     *
     * This validation is performed upfront to prevent partial execution
     * of an invalid plan, especially when a task can trigger a workflow
     * such as order cancellation.
     *
     * @param plan the plan generated by the planning service
     * @return an error message if the plan is invalid, otherwise null
     */

    private String validatePlan(AgentPlan plan) {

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

            // A dependency cannot be both mandatory and optional.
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
     *
     * currentlyVisiting contains tasks in the current traversal path.
     * Encountering one of these tasks again means that a cycle exists.
     *
     * visited contains tasks whose dependencies have already been checked.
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

        List<String> allDependencies = new ArrayList<>();
        allDependencies.addAll(task.dependsOn());
        allDependencies.addAll(task.optionalDependsOn());

        for (String dependencyId : allDependencies) {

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
    private AgentResult consolidateResults(String userMessage, List<AgentResult> results) {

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

        String response;

        if (successfulResults.size() >= 2) {
            try {
                response = responseSynthesizer.synthesize(
                        userMessage,
                        successfulResults);
            } catch (Exception exception) {
                response = successfulResults.stream()
                        .map(AgentResult::response)
                        .filter(Objects::nonNull)
                        .collect(Collectors.joining("\n\n"));
            }
        } else {
            response = successfulResults.stream()
                    .map(AgentResult::response)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining("\n\n"));
        }

        String failures = failedResults.stream()
                .map(result -> "Agent %s failed: %s".formatted(
                        result.agentName(),
                        result.error() == null ? "Unknown error" : result.error()))
                .collect(Collectors.joining("\n\n"));

        if (!failures.isBlank()) {
            response = response == null || response.isBlank()
                    ? failures
                    : response + "\n\n" + failures;
        }

        CancellationWorkflowContext cancellationContext = results.stream()
                .filter(Objects::nonNull)
                .filter(AgentResult::success)
                .map(AgentResult::data)
                .filter(CancellationWorkflowContext.class::isInstance)
                .map(CancellationWorkflowContext.class::cast)
                .findFirst()
                .orElse(null);

        String error = success ? null
                : results.stream()
                        .filter(Objects::nonNull)
                        .filter(result -> !result.success())
                        .map(AgentResult::error)
                        .filter(Objects::nonNull)
                        .filter(message -> message.contains("dependency")
                                && message.contains("failed"))
                        .findFirst()
                        .orElse("One or more agents failed.");

        return new AgentResult(
                "SupervisorAgent",
                success,
                response,
                error,
                new SupervisorExecutionData(results, cancellationContext));
    }

    /**
     * Returns tasks in an order that respects their dependencies.
     *
     * A task is added only after all its dependencies have been added.
     * The original plan order is preserved whenever possible.
     *
     * The plan must already have been validated, so all dependency
     * references exist and there are no circular dependencies.
     */

    private List<AgentTask> orderTasksByDependencies(List<AgentTask> tasks) {

        Map<String, AgentTask> tasksById = new HashMap<>();

        for (AgentTask task : tasks) {
            tasksById.put(task.taskId(), task);
        }

        // Sort tasks by priority before resolving dependencies.
        List<AgentTask> prioritizedTasks = tasks.stream()
                .sorted(Comparator.comparingInt(task -> getPriorityOrder(task.priority())))
                .toList();

        List<AgentTask> orderedTasks = new ArrayList<>();
        Set<String> visited = new HashSet<>();

        for (AgentTask task : prioritizedTasks) {
            addTaskAfterDependencies(task, tasksById, visited, orderedTasks);
        }

        return orderedTasks;
    }

    private int getPriorityOrder(TaskPriority priority) {
        return switch (priority) {
            case HIGH -> 0;
            case NORMAL -> 1;
            case LOW -> 2;
        };
    }

    /**
     * Adds a task after recursively adding all its dependencies.
     *
     * The visited set prevents a task from being added more than once.
     */

    private void addTaskAfterDependencies(
            AgentTask task,
            Map<String, AgentTask> tasksById,
            Set<String> visited,
            List<AgentTask> orderedTasks) {

        if (!visited.add(task.taskId())) {
            return;
        }

        // Mandatory dependencies.
        for (String dependencyId : task.dependsOn()) {

            AgentTask dependency = tasksById.get(dependencyId);

            addTaskAfterDependencies(
                    dependency,
                    tasksById,
                    visited,
                    orderedTasks);
        }

        // Optional dependencies.
        for (String dependencyId : task.optionalDependsOn()) {

            AgentTask dependency = tasksById.get(dependencyId);

            addTaskAfterDependencies(
                    dependency,
                    tasksById,
                    visited,
                    orderedTasks);
        }

        orderedTasks.add(task);
    }

}
