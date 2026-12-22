package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;
import com.ilucatero.springai.chat_cs_adv.multiagent.cancellation.CancellationAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.knowledge.KnowledgeAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.TaskPriority;
import com.ilucatero.springai.chat_cs_adv.multiagent.order.OrderAgent;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentTaskExecutorTest {

    @Mock
    private OrderAgent orderAgent;
    @Mock
    private KnowledgeAgent knowledgeAgent;
    @Mock
    private CancellationAgent cancellationAgent;

    private ExecutorService multiAgentExecutor;
    private AgentTaskExecutor taskExecutor;

    @BeforeEach
    void setUp() {
        multiAgentExecutor = Executors.newFixedThreadPool(3);
        taskExecutor = createTaskExecutor(Duration.ofSeconds(30));
    }

    private AgentTaskExecutor createTaskExecutor(Duration timeout) {
        return new AgentTaskExecutor(
                orderAgent,
                knowledgeAgent,
                cancellationAgent,
                multiAgentExecutor,
                timeout);
    }

    @AfterEach
    void tearDown() {
        multiAgentExecutor.shutdownNow();
    }

    @Test
    void shouldExecuteDependencyBeforeDependentTask() {

        var dependencyTask = task(
                "task-1",
                IntentType.ORDER_STATUS,
                "123",
                List.of());

        var dependentTask = task(
                "task-2",
                IntentType.GENERAL_QUESTION,
                null,
                List.of("task-1"));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(success("OrderAgent", "Order 123 is shipped."));

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(success("KnowledgeAgent", "The order has been shipped."));

        var results = taskExecutor.execute(
                "session-1",
                "Check order 123 and explain its situation.",
                List.of(),
                List.of(dependentTask, dependencyTask));

        assertThat(results).hasSize(2);

        InOrder inOrder = inOrder(orderAgent, knowledgeAgent);

        inOrder.verify(orderAgent).execute(any(AgentTask.class));
        inOrder.verify(knowledgeAgent).execute(any(AgentTask.class));
    }

    @Test
    void shouldPassDependencyResultsToDependentTask() {

        var dependencyTask = task(
                "task-1",
                IntentType.ORDER_STATUS,
                "123",
                List.of());

        var dependentTask = task(
                "task-2",
                IntentType.GENERAL_QUESTION,
                null,
                List.of("task-1"));

        var orderResult = success(
                "OrderAgent",
                "Order 123 is shipped.");

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(orderResult);

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(success(
                        "KnowledgeAgent",
                        "The order has been shipped."));

        taskExecutor.execute(
                "session-1",
                "Check order 123 and explain its situation.",
                List.of(),
                List.of(dependentTask, dependencyTask));

        ArgumentCaptor<AgentTask> taskCaptor = ArgumentCaptor.forClass(AgentTask.class);

        verify(knowledgeAgent).execute(taskCaptor.capture());

        assertThat(taskCaptor.getValue().dependencyResults())
                .containsExactly(orderResult);
    }

    @Test
    void shouldSkipTaskWhenMandatoryDependencyFails() {

        var orderTask = task(
                "task-1",
                IntentType.ORDER_STATUS,
                "123",
                List.of());

        var knowledgeTask = task(
                "task-2",
                IntentType.GENERAL_QUESTION,
                null,
                List.of("task-1"));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(failure(
                        "OrderAgent",
                        "Order service unavailable."));

        var results = taskExecutor.execute(
                "session-1",
                "Check order 123 and explain the situation.",
                List.of(),
                List.of(orderTask, knowledgeTask));

        verify(orderAgent).execute(any(AgentTask.class));
        verifyNoInteractions(knowledgeAgent);

        assertThat(results).hasSize(2);
        assertThat(results)
                .anySatisfy(result -> {
                    assertThat(result.success()).isFalse();
                    assertThat(result.error()).contains("dependency");
                    assertThat(result.error()).contains("failed");
                });
    }

    @Test
    void shouldExecuteTaskWhenOptionalDependencyFails() {

        var orderTask = task(
                "task-1",
                IntentType.ORDER_STATUS,
                "123",
                List.of());

        var knowledgeTask = taskWithOptionalDependency(
                "task-2",
                IntentType.GENERAL_QUESTION,
                "task-1");

        var orderFailure = failure(
                "OrderAgent",
                "Order service unavailable.");

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(orderFailure);

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(success(
                        "KnowledgeAgent",
                        "The return period is 30 calendar days."));

        var results = taskExecutor.execute(
                "session-1",
                "Check order 123 and explain the return policy.",
                List.of(),
                List.of(orderTask, knowledgeTask));

        verify(orderAgent).execute(any(AgentTask.class));

        ArgumentCaptor<AgentTask> taskCaptor = ArgumentCaptor.forClass(AgentTask.class);

        verify(knowledgeAgent).execute(taskCaptor.capture());

        var executedTask = taskCaptor.getValue();

        assertThat(executedTask.dependencyResults())
                .containsExactly(orderFailure);

        assertThat(executedTask.optionalDependsOn())
                .containsExactly("task-1");

        assertThat(results).hasSize(2);
    }

    @SuppressWarnings("null")
    @Test
    void shouldPassSuccessfulOptionalDependencyResultToDependentTask() {

        var orderTask = task(
                "task-1",
                IntentType.ORDER_STATUS,
                "123",
                List.of());

        var knowledgeTask = taskWithOptionalDependency(
                "task-2",
                IntentType.GENERAL_QUESTION,
                "task-1");

        var orderSuccess = success(
                "OrderAgent",
                "Order 123 is shipped.");

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(orderSuccess);

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(success(
                        "KnowledgeAgent",
                        "The return period is 30 calendar days."));

        var results = taskExecutor.execute(
                "session-1",
                "Check order 123 and explain the return policy.",
                List.of(),
                List.of(orderTask, knowledgeTask));

        ArgumentCaptor<AgentTask> taskCaptor = ArgumentCaptor.forClass(AgentTask.class);

        verify(knowledgeAgent).execute(taskCaptor.capture());

        assertThat(taskCaptor.getValue().dependencyResults())
                .containsExactly(orderSuccess);

        assertThat(results).hasSize(2);
        assertThat(results).allMatch(AgentResult::success);
    }

    @Test
    void shouldExecuteHighPriorityTaskBeforeLowPriorityTask() {

        var lowPriorityTask = taskWithPriority(
                "task-1",
                IntentType.ORDER_STATUS,
                "123",
                TaskPriority.LOW);

        var highPriorityTask = taskWithPriority(
                "task-2",
                IntentType.GENERAL_QUESTION,
                null,
                TaskPriority.HIGH);

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(success("KnowledgeAgent", "Policy answer."));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(success("OrderAgent", "Order answer."));

        taskExecutor.execute(
                "session-1",
                "Check order and policy.",
                List.of(),
                List.of(lowPriorityTask, highPriorityTask));

        // Then
        verify(knowledgeAgent).execute(any(AgentTask.class));
        verify(orderAgent).execute(any(AgentTask.class));
    }

    @Test
    void shouldExecuteDependencyBeforeHighPriorityDependentTask() {

        var lowPriorityTask = taskWithPriority(
                "task-1",
                IntentType.ORDER_STATUS,
                "123",
                TaskPriority.LOW);

        var highPriorityTask = taskWithPriorityAndDependency(
                "task-2",
                IntentType.GENERAL_QUESTION,
                "task-1",
                TaskPriority.HIGH);

        when(orderAgent.execute(any(AgentTask.class)))
                .thenReturn(success("OrderAgent", "Order answer."));

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(success("KnowledgeAgent", "Knowledge answer."));

        taskExecutor.execute(
                "session-1",
                "Explain order 123.",
                List.of(),
                List.of(highPriorityTask, lowPriorityTask));

        InOrder inOrder = inOrder(orderAgent, knowledgeAgent);

        inOrder.verify(orderAgent).execute(any(AgentTask.class));
        inOrder.verify(knowledgeAgent).execute(any(AgentTask.class));
    }

    @SuppressWarnings("null")
    @Test
    void shouldExecuteIndependentTasksInParallel() throws Exception {

        CountDownLatch startedTasks = new CountDownLatch(2);
        CountDownLatch releaseTasks = new CountDownLatch(1);
        AtomicBoolean executedInParallel = new AtomicBoolean(false);

        var orderTask = task(
                "task-1",
                IntentType.ORDER_STATUS,
                "123",
                List.of());

        var knowledgeTask = task(
                "task-2",
                IntentType.GENERAL_QUESTION,
                null,
                List.of());

        when(orderAgent.execute(any(AgentTask.class)))
                .thenAnswer(invocation -> {
                    startedTasks.countDown();

                    if (!startedTasks.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException(
                                "KnowledgeAgent was not started in parallel.");
                    }

                    executedInParallel.set(true);
                    releaseTasks.await(5, TimeUnit.SECONDS);

                    return success("OrderAgent", "Order answer.");
                });

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenAnswer(invocation -> {
                    startedTasks.countDown();

                    if (!startedTasks.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException(
                                "OrderAgent was not started in parallel.");
                    }

                    executedInParallel.set(true);
                    releaseTasks.countDown();

                    return success("KnowledgeAgent", "Policy answer.");
                });

        var results = taskExecutor.execute(
                "session-1",
                "Check order and return policy.",
                List.of(),
                List.of(orderTask, knowledgeTask));

        assertThat(results).hasSize(2);
        assertThat(results).allMatch(AgentResult::success);
        assertThat(executedInParallel).isTrue();
        assertThat(startedTasks.getCount()).isZero();
    }

    @Test
    void shouldContinueIndependentTasksWhenAnAgentThrowsException() {

        var orderTask = task(
                "task-1",
                IntentType.ORDER_STATUS,
                "123",
                List.of());

        var knowledgeTask = task(
                "task-2",
                IntentType.GENERAL_QUESTION,
                null,
                List.of());

        when(orderAgent.execute(any(AgentTask.class)))
                .thenThrow(new RuntimeException(
                        "Unexpected order service failure"));

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(success(
                        "KnowledgeAgent",
                        "The return period is 30 calendar days."));

        var results = taskExecutor.execute(
                "session-1",
                "Check order 123 and explain the return policy.",
                List.of(),
                List.of(orderTask, knowledgeTask));

        verify(orderAgent).execute(any(AgentTask.class));
        verify(knowledgeAgent).execute(any(AgentTask.class));

        assertThat(results).hasSize(2);

        assertThat(results)
                .anySatisfy(result -> {
                    assertThat(result.success()).isFalse();
                    assertThat(result.error())
                            .contains("Unexpected order service failure");
                });

        assertThat(results)
                .anySatisfy(result -> {
                    assertThat(result.success()).isTrue();
                    assertThat(result.response())
                            .contains("30 calendar days");
                });
    }

    @Test
    void shouldReturnFailureWhenAgentExecutionTimesOut() throws Exception {

        // Given
        var orderTask = task(
                "task-1",
                IntentType.ORDER_STATUS,
                "123",
                List.of());

        var started = new CountDownLatch(1);
        var neverReleased = new CountDownLatch(1);

        taskExecutor = createTaskExecutor(Duration.ofMillis(300));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenAnswer(invocation -> {
                    started.countDown();
                    neverReleased.await();
                    return success("OrderAgent", "Order answer.");
                });

        // When
        var results = taskExecutor.execute(
                "session-1",
                "Check order 123.",
                List.of(),
                List.of(orderTask));

        // Then
        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();

        assertThat(results).hasSize(1);

        assertThat(results.get(0).success()).isFalse();
        assertThat(results.get(0).agentName()).isEqualTo("OrderAgent");
        assertThat(results.get(0).error()).contains("timed out");
    }

    @Test
    void shouldPreserveSuccessfulResultsWhenAnotherAgentTimesOut()
            throws Exception {

        // Given
        var orderTask = task(
                "task-1",
                IntentType.ORDER_STATUS,
                "123",
                List.of());

        var knowledgeTask = task(
                "task-2",
                IntentType.GENERAL_QUESTION,
                null,
                List.of());

        var orderStarted = new CountDownLatch(1);
        var neverReleased = new CountDownLatch(1);

        taskExecutor = createTaskExecutor(Duration.ofMillis(300));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenAnswer(invocation -> {
                    orderStarted.countDown();
                    neverReleased.await();
                    return success("OrderAgent", "Order answer.");
                });

        when(knowledgeAgent.execute(any(AgentTask.class)))
                .thenReturn(success(
                        "KnowledgeAgent",
                        "The return period is 30 calendar days."));

        // When
        var results = taskExecutor.execute(
                "session-1",
                "Check order 123 and explain the return policy.",
                List.of(),
                List.of(orderTask, knowledgeTask));

        // Then
        assertThat(orderStarted.await(1, TimeUnit.SECONDS)).isTrue();

        assertThat(results).hasSize(2);

        assertThat(results)
                .anySatisfy(result -> {
                    assertThat(result.success()).isFalse();
                    assertThat(result.agentName()).isEqualTo("OrderAgent");
                    assertThat(result.error()).contains("timed out");
                });

        assertThat(results)
                .anySatisfy(result -> {
                    assertThat(result.success()).isTrue();
                    assertThat(result.agentName()).isEqualTo("KnowledgeAgent");
                    assertThat(result.response())
                            .contains("30 calendar days");
                });

        verify(knowledgeAgent).execute(any(AgentTask.class));
    }

    @Test
    void shouldSkipDependentTaskWhenDependencyTimesOut()
            throws Exception {

        // Given
        var orderTask = task(
                "task-1",
                IntentType.ORDER_STATUS,
                "123",
                List.of());

        var knowledgeTask = task(
                "task-2",
                IntentType.GENERAL_QUESTION,
                null,
                List.of("task-1"));

        var started = new CountDownLatch(1);
        var neverReleased = new CountDownLatch(1);

        taskExecutor = createTaskExecutor(Duration.ofMillis(300));

        when(orderAgent.execute(any(AgentTask.class)))
                .thenAnswer(invocation -> {
                    started.countDown();
                    neverReleased.await();
                    return success("OrderAgent", "Order answer.");
                });

        // When
        var results = taskExecutor.execute(
                "session-1",
                "Check order 123 and explain the situation.",
                List.of(),
                List.of(orderTask, knowledgeTask));

        // Then
        assertThat(started.await(1, TimeUnit.SECONDS)).isTrue();

        assertThat(results).hasSize(2);

        verify(orderAgent).execute(any(AgentTask.class));
        verifyNoInteractions(knowledgeAgent);

        assertThat(results)
                .anySatisfy(result -> {
                    assertThat(result.success()).isFalse();
                    assertThat(result.error()).contains("timed out");
                });

        assertThat(results)
                .anySatisfy(result -> {
                    assertThat(result.success()).isFalse();
                    assertThat(result.error()).contains("dependency");
                    assertThat(result.error()).contains("failed");
                });
    }

    private AgentTask task(
            String taskId,
            IntentType intent,
            String orderId,
            List<String> dependsOn) {

        return new AgentTask(
                taskId,
                "session-1",
                "Test message",
                intent,
                orderId,
                null,
                List.of(),
                dependsOn);
    }

    private AgentTask taskWithOptionalDependency(
            String taskId,
            IntentType intent,
            String optionalDependency) {

        return new AgentTask(
                taskId,
                "session-1",
                "Test message",
                intent,
                null,
                null,
                List.of(),
                List.of(),
                List.of(optionalDependency),
                List.of(),
                TaskPriority.NORMAL);
    }

    private AgentTask taskWithPriority(
            String taskId,
            IntentType intent,
            String orderId,
            TaskPriority priority) {

        return new AgentTask(
                taskId,
                "session-1",
                "Test message",
                intent,
                orderId,
                null,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                priority);
    }

    private AgentTask taskWithPriorityAndDependency(
            String taskId,
            IntentType intent,
            String dependency,
            TaskPriority priority) {

        return new AgentTask(
                taskId,
                "session-1",
                "Test message",
                intent,
                null,
                null,
                List.of(),
                List.of(dependency),
                List.of(),
                List.of(),
                priority);
    }

    private AgentResult success(String agentName, String response) {
        return new AgentResult(agentName, true, response, null, null);
    }

    private AgentResult failure(String agentName, String error) {
        return new AgentResult(agentName, false, null, error, null);
    }
}
