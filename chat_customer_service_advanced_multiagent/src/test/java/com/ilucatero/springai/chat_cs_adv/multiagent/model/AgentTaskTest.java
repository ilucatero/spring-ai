package com.ilucatero.springai.chat_cs_adv.multiagent.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;

class AgentTaskTest {

    @Test
    void shouldCreateTaskWithDependencies() {

        // Given
        var task = new AgentTask(
                "task-2",
                "session-1",
                "Analyze cancellation possibilities.",
                IntentType.GENERAL_QUESTION,
                "123",
                null,
                List.of(),
                List.of("task-1"));

        // Then
        assertThat(task.taskId()).isEqualTo("task-2");
        assertThat(task.dependsOn()).containsExactly("task-1");
    }

    @Test
    void shouldInitializeDependenciesWhenNull() {

        // Given / When
        var task = new AgentTask(
                "task-1",
                "session-1",
                "Check order 123.",
                IntentType.ORDER_STATUS,
                "123",
                null,
                List.of(),
                null);

        // Then
        assertThat(task.dependsOn()).isEmpty();
    }

    @Test
    void shouldKeepBackwardCompatibilityWithExistingConstructor() {

        // Given / When
        var task = new AgentTask(
                "session-1",
                "Check order 123.",
                IntentType.ORDER_STATUS,
                "123",
                null);

        // Then
        assertThat(task.taskId()).isNull();
        assertThat(task.dependsOn()).isEmpty();
        assertThat(task.intent()).isEqualTo(IntentType.ORDER_STATUS);
    }
}
