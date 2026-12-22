package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class AgentPlanValidatorTest {

    private AgentPlanValidator validator;

    @BeforeEach
    void setUp() {
        validator = new AgentPlanValidator();
    }

    @Test
    void shouldRejectNullPlan() {

        String error = validator.validate(null);

        assertThat(error)
                .isEqualTo("The execution plan is missing.");
    }

    @Test
    void shouldRejectPlanWithoutTasks() {

        var plan = new AgentPlan(List.of());

        String error = validator.validate(plan);

        assertThat(error)
                .isEqualTo("The execution plan contains no tasks.");
    }

    @Test
    void shouldRejectPlanWithTooManyTasks() {

        var plan = new AgentPlan(List.of(
                task("task-1", IntentType.ORDER_STATUS, "123"),
                task("task-2", IntentType.ORDER_STATUS, "456"),
                task("task-3", IntentType.GENERAL_QUESTION, null),
                task("task-4", IntentType.CANCEL_ORDER, "789")));

        String error = validator.validate(plan);

        assertThat(error)
                .contains("maximum");
    }

    @Test
    void shouldRejectPlanWithDuplicateTasks() {

        var task1 = task("task-1", IntentType.ORDER_STATUS, "123");
        var task2 = task("task-2", IntentType.ORDER_STATUS, "123");

        String error = validator.validate(
                new AgentPlan(List.of(task1, task2)));

        assertThat(error)
                .isEqualTo("The execution plan contains duplicate tasks.");
    }

    @Test
    void shouldRejectPlanWithDuplicateTaskIds() {

        var task1 = task("task-1", IntentType.ORDER_STATUS, "123");
        var task2 = task("task-1", IntentType.GENERAL_QUESTION, null);

        String error = validator.validate(
                new AgentPlan(List.of(task1, task2)));

        assertThat(error)
                .isEqualTo("The execution plan contains duplicate taskIds.");
    }

    @Test
    void shouldRejectPlanWithUnknownDependency() {

        var task = new AgentTask(
                "task-1",
                "session-1",
                "Explain the order situation.",
                IntentType.GENERAL_QUESTION,
                null,
                null,
                List.of(),
                List.of("unknown-task"));

        String error = validator.validate(
                new AgentPlan(List.of(task)));

        assertThat(error)
                .contains("unknown taskId");
    }

    @Test
    void shouldRejectTaskDependingOnItself() {

        var task = new AgentTask(
                "task-1",
                "session-1",
                "Check order 123.",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                List.of("task-1"));

        String error = validator.validate(
                new AgentPlan(List.of(task)));

        assertThat(error)
                .isEqualTo("A task cannot depend on itself.");
    }

    @Test
    void shouldRejectPlanWithCircularDependencies() {

        var task1 = new AgentTask(
                "task-1",
                "session-1",
                "Check order 123.",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                List.of("task-2"));

        var task2 = new AgentTask(
                "task-2",
                "session-1",
                "Explain cancellation possibilities.",
                IntentType.GENERAL_QUESTION,
                "123",
                null,
                List.of(),
                List.of("task-1"));

        String error = validator.validate(
                new AgentPlan(List.of(task1, task2)));

        assertThat(error)
                .isEqualTo(
                        "The execution plan contains circular dependencies.");
    }

    @Test
    void shouldRejectDependencyDeclaredAsBothMandatoryAndOptional() {

        var task1 = task("task-1", IntentType.ORDER_STATUS, "123");

        var task2 = new AgentTask(
                "task-2",
                "session-1",
                "Explain the order situation.",
                IntentType.GENERAL_QUESTION,
                null,
                null,
                List.of(),
                List.of("task-1"),
                List.of("task-1"),
                List.of());

        String error = validator.validate(
                new AgentPlan(List.of(task1, task2)));

        assertThat(error)
                .isEqualTo(
                        "A dependency cannot be both mandatory and optional.");
    }

    @Test
    void shouldAcceptValidPlanWithMandatoryAndOptionalDependencies() {

        var task1 = task("task-1", IntentType.ORDER_STATUS, "123");

        var task2 = new AgentTask(
                "task-2",
                "session-1",
                "Explain the order situation.",
                IntentType.GENERAL_QUESTION,
                null,
                null,
                List.of(),
                List.of("task-1"),
                List.of(),
                List.of());

        String error = validator.validate(
                new AgentPlan(List.of(task1, task2)));

        assertThat(error).isNull();
    }

    private AgentTask task(
            String taskId,
            IntentType intent,
            String orderId) {

        return new AgentTask(
                taskId,
                "session-1",
                "Test message",
                intent,
                orderId,
                null,
                List.of(),
                List.of());
    }
}
