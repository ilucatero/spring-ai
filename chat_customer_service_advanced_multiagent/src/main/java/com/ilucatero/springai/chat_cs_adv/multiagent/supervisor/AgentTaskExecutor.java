package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;
import com.ilucatero.springai.chat_cs_adv.multiagent.cancellation.CancellationAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.knowledge.KnowledgeAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.TaskPriority;
import com.ilucatero.springai.chat_cs_adv.multiagent.order.OrderAgent;

import org.springframework.ai.chat.messages.Message;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;

import org.springframework.beans.factory.annotation.Value;

import java.time.Duration;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.CancellationException;

@Component
class AgentTaskExecutor {

    private final OrderAgent orderAgent;
    private final KnowledgeAgent knowledgeAgent;
    private final CancellationAgent cancellationAgent;
    private final ExecutorService multiAgentExecutor;
    private final Duration executionTimeout;

    public AgentTaskExecutor(
            OrderAgent orderAgent,
            KnowledgeAgent knowledgeAgent,
            CancellationAgent cancellationAgent,
            ExecutorService multiAgentExecutor,
            @Value("${multi-agent.execution-timeout:30s}") Duration executionTimeout) {

        this.orderAgent = orderAgent;
        this.knowledgeAgent = knowledgeAgent;
        this.cancellationAgent = cancellationAgent;
        this.multiAgentExecutor = multiAgentExecutor;
        this.executionTimeout = executionTimeout;
    }

    /**
     * Executes all tasks while respecting their dependencies and priorities.
     */
    List<AgentResult> execute(
            String sessionId,
            String userMessage,
            List<Message> conversationHistory,
            List<AgentTask> tasks) {

        List<Message> history = conversationHistory == null
                ? List.of()
                : List.copyOf(conversationHistory);

        List<AgentTask> orderedTasks = orderTasksByDependencies(tasks);

        Map<String, AgentResult> resultsByTaskId = new HashMap<>();
        List<AgentResult> results = new ArrayList<>();
        Set<String> completedTaskIds = new HashSet<>();

        while (completedTaskIds.size() < orderedTasks.size()) {

            List<AgentTask> readyTasks = orderedTasks.stream()
                    .filter(task -> !completedTaskIds.contains(task.taskId()))
                    .filter(task -> {
                        List<String> dependencyIds = new ArrayList<>();
                        dependencyIds.addAll(task.dependsOn());
                        dependencyIds.addAll(task.optionalDependsOn());

                        return completedTaskIds.containsAll(dependencyIds);
                    })
                    .toList();

            if (readyTasks.isEmpty()) {
                throw new IllegalStateException(
                        "No executable task found. The execution plan may contain a dependency cycle.");
            }

            List<Future<AgentResult>> futures = new ArrayList<>();

            for (AgentTask plannedTask : readyTasks) {

                Optional<AgentResult> failedDependency = plannedTask.dependsOn()
                        .stream()
                        .map(resultsByTaskId::get)
                        .filter(Objects::nonNull)
                        .filter(result -> !result.success())
                        .findFirst();

                if (failedDependency.isPresent()) {
                    futures.add(CompletableFuture.completedFuture(
                            createSkippedResult(plannedTask, failedDependency.get())));
                    continue;
                }

                AgentTask task = prepareTask(
                        plannedTask,
                        sessionId,
                        userMessage,
                        history,
                        resultsByTaskId);

                futures.add(multiAgentExecutor.submit(() -> executeSafely(task)));
            }

            long deadline = System.nanoTime() + executionTimeout.toNanos();

            for (int i = 0; i < readyTasks.size(); i++) {

                AgentTask task = readyTasks.get(i);
                Future<AgentResult> future = futures.get(i);

                AgentResult result;
                try {
                    if (future.isDone()) {
                        result = future.get();
                    } else {
                        long remainingTime = deadline - System.nanoTime();

                        if (remainingTime <= 0) {
                            throw new TimeoutException();
                        }

                        result = future.get(remainingTime, TimeUnit.NANOSECONDS);
                    }

                } catch (TimeoutException exception) {
                    future.cancel(true);
                    result = createFailedResult(task, "Execution timed out after " + executionTimeout);

                } catch (InterruptedException exception) {
                    future.cancel(true);
                    Thread.currentThread().interrupt();
                    result = createFailedResult(task, "Execution was interrupted.");

                } catch (ExecutionException | CancellationException exception) {
                    result = createFailedResult(
                            task,
                            exception.getMessage() == null
                                    ? "Task execution failed."
                                    : exception.getMessage());
                }

                resultsByTaskId.put(task.taskId(), result);
                results.add(result);
                completedTaskIds.add(task.taskId());
            }
        }

        return List.copyOf(results);
    }

    private AgentResult createFailedResult(AgentTask task, String error) {
        return new AgentResult(
                getAgentName(task.intent()),
                false,
                null,
                error,
                null);
    }

    private AgentTask prepareTask(
            AgentTask plannedTask,
            String sessionId,
            String userMessage,
            List<Message> history,
            Map<String, AgentResult> resultsByTaskId) {

        String taskMessage = plannedTask.userMessage();

        if (taskMessage == null || taskMessage.isBlank()) {
            taskMessage = userMessage;
        }

        List<String> allDependencyIds = new ArrayList<>();
        allDependencyIds.addAll(plannedTask.dependsOn());
        allDependencyIds.addAll(plannedTask.optionalDependsOn());

        List<AgentResult> dependencyResults = allDependencyIds.stream()
                .map(resultsByTaskId::get)
                .filter(Objects::nonNull)
                .toList();

        return new AgentTask(
                plannedTask.taskId(),
                sessionId,
                taskMessage,
                plannedTask.intent(),
                plannedTask.orderId(),
                plannedTask.reason(),
                history,
                plannedTask.dependsOn(),
                plannedTask.optionalDependsOn(),
                dependencyResults,
                plannedTask.priority());
    }

    private AgentResult createSkippedResult(
            AgentTask task,
            AgentResult dependency) {

        return new AgentResult(
                "SupervisorAgent",
                false,
                null,
                "Task '%s' was skipped because dependency '%s' failed: %s"
                        .formatted(
                                task.taskId(),
                                dependency.agentName(),
                                dependency.error()),
                null);
    }

    private AgentResult executeSafely(AgentTask task) {
        try {
            return executeTask(task);
        } catch (Exception exception) {
            return new AgentResult(
                    getAgentName(task.intent()),
                    false,
                    null,
                    exception.getMessage() == null
                            ? exception.getClass().getSimpleName()
                            : exception.getMessage(),
                    null);
        }
    }

    /**
     * Delegates a task to its specialized agent.
     */
    private AgentResult executeTask(AgentTask task) {
        return switch (task.intent()) {
            case ORDER_STATUS -> orderAgent.execute(task);
            case GENERAL_QUESTION -> knowledgeAgent.execute(task);
            case CANCEL_ORDER -> cancellationAgent.execute(task);
        };
    }

    private String getAgentName(IntentType intent) {
        return switch (intent) {
            case ORDER_STATUS -> "OrderAgent";
            case GENERAL_QUESTION -> "KnowledgeAgent";
            case CANCEL_ORDER -> "CancellationAgent";
        };
    }

    /**
     * Returns tasks in priority order while respecting dependencies.
     */
    private List<AgentTask> orderTasksByDependencies(List<AgentTask> tasks) {

        Map<String, AgentTask> tasksById = new HashMap<>();
        for (AgentTask task : tasks) {
            tasksById.put(task.taskId(), task);
        }

        List<AgentTask> prioritizedTasks = tasks.stream()
                .sorted(Comparator.comparingInt(
                        task -> getPriorityOrder(task.priority())))
                .toList();

        List<AgentTask> orderedTasks = new ArrayList<>();
        Set<String> visited = new HashSet<>();

        for (AgentTask task : prioritizedTasks) {
            addTaskAfterDependencies(
                    task,
                    tasksById,
                    visited,
                    orderedTasks);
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

    private void addTaskAfterDependencies(
            AgentTask task,
            Map<String, AgentTask> tasksById,
            Set<String> visited,
            List<AgentTask> orderedTasks) {

        if (!visited.add(task.taskId())) {
            return;
        }

        for (String dependencyId : task.dependsOn()) {
            addTaskAfterDependencies(
                    tasksById.get(dependencyId),
                    tasksById,
                    visited,
                    orderedTasks);
        }

        for (String dependencyId : task.optionalDependsOn()) {
            addTaskAfterDependencies(
                    tasksById.get(dependencyId),
                    tasksById,
                    visited,
                    orderedTasks);
        }

        orderedTasks.add(task);
    }
}
