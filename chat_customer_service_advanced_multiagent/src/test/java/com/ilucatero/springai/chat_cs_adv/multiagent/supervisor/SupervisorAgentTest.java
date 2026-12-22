package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.messages.Message;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import org.springframework.ai.chat.messages.UserMessage;

import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;

@ExtendWith(MockitoExtension.class)
class SupervisorAgentTest {

    @Mock
    private AgentPlanningService planningService;
    @Mock
    private AgentPlanValidator planValidator;
    @Mock
    private AgentTaskExecutor taskExecutor;
    @Mock
    private AgentResultConsolidator resultConsolidator;

    private SupervisorAgent supervisorAgent;

    @BeforeEach
    void setUp() {
        supervisorAgent = new SupervisorAgent(
                planningService,
                planValidator,
                taskExecutor,
                resultConsolidator);
    }

    @Test
    void shouldCreatePlanFromUserMessage() {

        // Given
        var sessionId = "session-1";
        var userMessage = "What is the status of order 123?";
        var plan = new AgentPlan(List.of());

        when(planningService.createPlan(eq(userMessage), anyList()))
                .thenReturn(plan);
        when(planValidator.validate(plan))
                .thenReturn("Invalid plan");

        // When
        supervisorAgent.execute(sessionId, userMessage);

        // Then
        verify(planningService).createPlan(eq(userMessage), anyList());
    }

    @Test
    void shouldValidateGeneratedPlan() {

        // Given
        var sessionId = "session-1";
        var userMessage = "What is the status of order 123?";
        var task = mock(AgentTask.class);
        var plan = new AgentPlan(List.of(task));

        when(planningService.createPlan(eq(userMessage), anyList()))
                .thenReturn(plan);
        when(planValidator.validate(plan))
                .thenReturn("Invalid plan");

        // When
        supervisorAgent.execute(sessionId, userMessage);

        // Then
        verify(planValidator).validate(plan);
    }

    @Test
    void shouldNotExecuteTasksWhenPlanIsInvalid() {

        // Given
        var sessionId = "session-1";
        var userMessage = "What is the status of order 123?";
        var plan = new AgentPlan(List.of());

        when(planningService.createPlan(eq(userMessage), anyList()))
                .thenReturn(plan);
        when(planValidator.validate(plan))
                .thenReturn("Invalid plan");

        // When
        var result = supervisorAgent.execute(sessionId, userMessage);

        // Then
        assertThat(result.success()).isFalse();

        verifyNoInteractions(taskExecutor, resultConsolidator);
    }

    @Test
    void shouldExecuteTasksWhenPlanIsValid() {

        // Given
        var sessionId = "session-1";
        var userMessage = "What is the status of order 123?";

        var task = mock(AgentTask.class);
        var plan = new AgentPlan(List.of(task));

        var agentResult = new AgentResult(
                "OrderAgent",
                true,
                "Order is shipped.",
                null,
                null);

        when(planningService.createPlan(eq(userMessage), anyList()))
                .thenReturn(plan);
        when(planValidator.validate(plan))
                .thenReturn(null);
        when(taskExecutor.execute(
                eq(sessionId),
                eq(userMessage),
                anyList(),
                eq(plan.tasks()))).thenReturn(List.of(agentResult));

        // When
        var result = supervisorAgent.execute(sessionId, userMessage);

        // Then
        assertThat(result.success()).isTrue();
        assertThat(result.response()).isEqualTo("Order is shipped.");

        verify(taskExecutor).execute(
                eq(sessionId),
                eq(userMessage),
                anyList(),
                eq(plan.tasks()));
        verifyNoInteractions(resultConsolidator);
    }

    @Test
    void shouldReturnDirectResultWhenPlanContainsOneTask() {

        // Given
        var sessionId = "session-1";
        var userMessage = "What is the status of order 123?";

        var task = mock(AgentTask.class);
        var plan = new AgentPlan(List.of(task));

        var agentResult = new AgentResult(
                "OrderAgent",
                true,
                "Order is shipped.",
                null,
                null);

        when(planningService.createPlan(eq(userMessage), anyList()))
                .thenReturn(plan);
        when(planValidator.validate(plan))
                .thenReturn(null);
        when(taskExecutor.execute(
                eq(sessionId),
                eq(userMessage),
                anyList(),
                eq(plan.tasks()))).thenReturn(List.of(agentResult));

        // When
        var result = supervisorAgent.execute(sessionId, userMessage);

        // Then
        assertThat(result).isSameAs(agentResult);

        verifyNoInteractions(resultConsolidator);
    }

    @Test
    void shouldConsolidateResultsWhenPlanContainsMultipleTasks() {

        // Given
        var sessionId = "session-1";
        var userMessage = "What is the status of order 123 and what is your return policy?";

        var firstTask = mock(AgentTask.class);
        var secondTask = mock(AgentTask.class);
        var plan = new AgentPlan(List.of(firstTask, secondTask));

        var orderResult = new AgentResult(
                "OrderAgent",
                true,
                "Order is shipped.",
                null,
                null);

        var knowledgeResult = new AgentResult(
                "KnowledgeAgent",
                true,
                "You can return an item within 30 days.",
                null,
                null);

        var consolidatedResult = new AgentResult(
                "SupervisorAgent",
                true,
                "Order is shipped.\n\nYou can return an item within 30 days.",
                null,
                null);

        var taskResults = List.of(orderResult, knowledgeResult);

        when(planningService.createPlan(eq(userMessage), anyList()))
                .thenReturn(plan);
        when(planValidator.validate(plan))
                .thenReturn(null);
        when(taskExecutor.execute(
                eq(sessionId),
                eq(userMessage),
                anyList(),
                eq(plan.tasks()))).thenReturn(taskResults);
        when(resultConsolidator.consolidate(userMessage, taskResults))
                .thenReturn(consolidatedResult);

        // When
        var result = supervisorAgent.execute(sessionId, userMessage);

        // Then
        assertThat(result).isSameAs(consolidatedResult);

        verify(resultConsolidator).consolidate(userMessage, taskResults);
    }

    @Test
    void shouldPassConversationHistoryToPlanningAndExecution() {

        // Given
        var sessionId = "session-1";
        var userMessage = "And what about order 123?";

        List<Message> history = List.of(
                new UserMessage("What is the status of order 123?"));

        var task = mock(AgentTask.class);
        var plan = new AgentPlan(List.of(task));

        var agentResult = new AgentResult(
                "OrderAgent",
                true,
                "Order is shipped.",
                null,
                null);

        when(planningService.createPlan(userMessage, history))
                .thenReturn(plan);
        when(planValidator.validate(plan))
                .thenReturn(null);
        when(taskExecutor.execute(
                sessionId,
                userMessage,
                history,
                plan.tasks())).thenReturn(List.of(agentResult));

        // When
        supervisorAgent.execute(sessionId, userMessage, history);

        // Then
        verify(planningService).createPlan(userMessage, history);
        verify(taskExecutor).execute(
                sessionId,
                userMessage,
                history,
                plan.tasks());
    }

    @Test
    void shouldReturnFailureWhenPlanningFails() {

        // Given
        var sessionId = "session-1";
        var userMessage = "What is the status of order 123?";

        when(planningService.createPlan(eq(userMessage), anyList()))
                .thenThrow(new RuntimeException("Planning unavailable"));

        // When
        var result = supervisorAgent.execute(sessionId, userMessage);

        // Then
        assertThat(result.success()).isFalse();
        assertThat(result.error()).isNotBlank();

        verifyNoInteractions(planValidator, taskExecutor, resultConsolidator);
    }

    @Test
    void shouldReturnFailureWhenTaskExecutionFails() {

        // Given
        var sessionId = "session-1";
        var userMessage = "What is the status of order 123?";

        var task = mock(AgentTask.class);
        var plan = new AgentPlan(List.of(task));

        when(planningService.createPlan(eq(userMessage), anyList()))
                .thenReturn(plan);
        when(planValidator.validate(plan))
                .thenReturn(null);
        when(taskExecutor.execute(
                eq(sessionId),
                eq(userMessage),
                anyList(),
                eq(plan.tasks()))).thenThrow(new RuntimeException("Execution unavailable"));

        // When
        var result = supervisorAgent.execute(sessionId, userMessage);

        // Then
        assertThat(result.success()).isFalse();
        assertThat(result.error()).isNotBlank();

        verifyNoInteractions(resultConsolidator);
    }
}
