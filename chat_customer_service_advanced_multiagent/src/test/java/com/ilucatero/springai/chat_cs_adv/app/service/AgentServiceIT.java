package com.ilucatero.springai.chat_cs_adv.app.service;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.ilucatero.springai.chat_cs_adv.app.model.AgentRequest;
import com.ilucatero.springai.chat_cs_adv.app.model.AgentResponse;
import com.ilucatero.springai.chat_cs_adv.app.model.IntentType;
import com.ilucatero.springai.chat_cs_adv.app.tool.OrderStatusTool;
import com.ilucatero.springai.chat_cs_adv_rag.KnowledgeService;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentPlan;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import com.ilucatero.springai.chat_cs_adv.multiagent.supervisor.AgentPlanningService;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientBuilderCustomizer;
import org.springframework.ai.mcp.SyncMcpToolCallbackProvider;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ilucatero.springai.chat_cs_adv.multiagent.supervisor.SupervisorAgent;
import org.springframework.context.ApplicationContext;
import org.springframework.beans.factory.annotation.Qualifier;
import com.ilucatero.springai.chat_cs_adv.multiagent.order.OrderAgent;
import java.util.concurrent.ExecutorService;

@SpringBootTest(properties = {
        "multi-agent.openai.request-timeout=500ms",
        "spring.ai.openai.timeout=500ms",
        "spring.ai.openai.max-retries=0",
        "spring.ai.mcp.client.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:agent-service-it;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
})
@Import(AgentServiceIT.NoMcpServerConfiguration.class)
class AgentServiceIT {

    private static final WireMockServer wireMock = new WireMockServer(options().dynamicPort());

    @TestConfiguration(proxyBeanMethods = false)
    static class NoMcpServerConfiguration {

        @Bean
        @Primary
        SyncMcpToolCallbackProvider syncMcpToolCallbackProvider() {
            var provider = mock(SyncMcpToolCallbackProvider.class);
            when(provider.getToolCallbacks()).thenReturn(new ToolCallback[0]);
            return provider;
        }
    }

    @Autowired
    private AgentService agentService;
    @MockitoBean
    private KnowledgeService knowledgeService;
    @MockitoBean
    private AgentPlanningService planningService;
    @Autowired
    private ApplicationContext applicationContext;
    @Autowired
    private SupervisorAgent supervisorAgent;
    @Autowired
    @Qualifier("multiAgentExecutor")
    private ExecutorService multiAgentExecutor;
    @Autowired
    private OrderAgent orderAgent;

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        wireMock.start();

        registry.add(
                "spring.ai.openai.base-url",
                () -> "http://localhost:" + wireMock.port());

        registry.add("spring.ai.openai.api-key", () -> "test-key");

        registry.add(
                "spring.ai.openai.chat.model",
                () -> "gpt-4o-mini");
    }

    @AfterAll
    static void stopWireMock() {
        wireMock.stop();
    }

    @BeforeEach
    void configureModelResponses() {

        wireMock.resetAll();

        // First LLM response: request the order status tool.
        wireMock.stubFor(post(urlPathEqualTo("/chat/completions"))
                .inScenario("order-status")
                .whenScenarioStateIs(Scenario.STARTED)
                .willSetStateTo("after-tool")
                .willReturn(okJson("""
                        {
                          "id": "chatcmpl-test-1",
                          "object": "chat.completion",
                          "created": 1760000000,
                          "model": "gpt-4o-mini",
                          "choices": [{
                            "index": 0,
                            "message": {
                              "role": "assistant",
                              "content": null,
                              "tool_calls": [{
                                "id": "call_status_1",
                                "type": "function",
                                "function": {
                                  "name": "%s",
                                  "arguments": "{\\"orderId\\":\\"123\\"}"
                                }
                              }]
                            },
                            "finish_reason": "tool_calls"
                          }]
                        }
                        """.formatted(OrderStatusTool.TOOL_NAME_GET_ORDER))));

        // Second LLM response: formulate the final answer.
        wireMock.stubFor(post(urlPathEqualTo("/chat/completions"))
                .inScenario("order-status")
                .whenScenarioStateIs("after-tool")
                .willReturn(okJson("""
                        {
                          "id": "chatcmpl-test-2",
                          "object": "chat.completion",
                          "created": 1760000001,
                          "model": "gpt-4o-mini",
                          "choices": [{
                            "index": 0,
                            "message": {
                              "role": "assistant",
                              "content": "La commande 123 est en cours de traitement."
                            },
                            "finish_reason": "stop"
                          }]
                        }
                        """)));
    }

    @Test
    void shouldCallOrderStatusToolForOrderQuestion() {

        // Given
        var request = new AgentRequest(
                "Donne-moi les informations de ma commande 123.",
                null);

        when(planningService.createPlan(anyString(), any()))
                .thenReturn(new AgentPlan(java.util.List.of(
                        new AgentTask(
                                "task-1",
                                "session-test",
                                "Donne-moi les informations de ma commande 123.",
                                IntentType.ORDER_STATUS,
                                "123",
                                null,
                                java.util.List.of(),
                                java.util.List.of()))));

        // When
        var response = agentService.executeTask(request);

        // Then
        assertThat(response.status())
                .isEqualTo(AgentResponse.Status.COMPLETED);

        assertThat(response.answer())
                .contains("commande 123");

        assertThat(response.toolExecutions())
                .extracting("toolName")
                .containsExactly(OrderStatusTool.TOOL_NAME_GET_ORDER);

        assertThat(response.toolExecutions().get(0).arguments())
                .anyMatch(arg -> arg.contains("123"));

        wireMock.verify(2, postRequestedFor(
                urlPathEqualTo("/chat/completions")));
    }

    @Test
    void shouldNotInventAnswerWhenNoRelevantKnowledgeIsFound() {

        // Given
        var request = new AgentRequest(
                "Do you offer product exchanges?",
                null);

        when(planningService.createPlan(anyString(), any()))
                .thenReturn(new AgentPlan(java.util.List.of(
                        new AgentTask(
                                "task-1",
                                "session-test",
                                "Do you offer product exchanges?",
                                IntentType.GENERAL_QUESTION,
                                null,
                                null,
                                java.util.List.of(),
                                java.util.List.of()))));

        when(knowledgeService.retrieveContext(anyString()))
                .thenReturn("");

        // When
        var response = agentService.executeTask(request);

        // Then
        assertThat(response.status())
                .isEqualTo(AgentResponse.Status.COMPLETED);

        assertThat(response.answer())
                .containsIgnoringCase("don't have enough relevant information");

        // KnowledgeAgent returns directly without calling the LLM.
        wireMock.verify(0, postRequestedFor(
                urlPathEqualTo("/chat/completions")));
    }

    @Test
    void shouldRegisterAndInjectMultiAgentComponents() {

        // Given
        // Spring application context is started.

        // When
        var supervisorBean = applicationContext.getBean(SupervisorAgent.class);
        var chatClientBuilderCustomizers = applicationContext.getBeansOfType(ChatClientBuilderCustomizer.class);

        // Then
        assertThat(chatClientBuilderCustomizers).isNotEmpty();

        assertThat(supervisorBean)
                .isNotNull()
                .isSameAs(supervisorAgent);

        assertThat(applicationContext.containsBean("agentPlanValidator"))
                .isTrue();

        assertThat(applicationContext.containsBean("agentTaskExecutor"))
                .isTrue();

        assertThat(applicationContext.containsBean("agentResultConsolidator"))
                .isTrue();

        assertThat(multiAgentExecutor)
                .isNotNull();

        assertThat(multiAgentExecutor.isShutdown())
                .isFalse();

    }

    @Test
    void shouldReturnFailureWhenOpenAiRequestTimesOut() {

        // Given
        wireMock.stubFor(post(urlPathEqualTo("/chat/completions"))
                .willReturn(aResponse()
                        .withFixedDelay(2000)
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{}")));

        var task = new AgentTask(
                "task-timeout",
                "session-test",
                "Donne-moi les informations de ma commande 123.",
                IntentType.ORDER_STATUS,
                "123",
                null,
                java.util.List.of(),
                java.util.List.of());

        // When
        var result = orderAgent.execute(task);

        // Then
        assertThat(result.success()).isFalse();
        assertThat(result.agentName()).isEqualTo("OrderAgent");
        assertThat(result.error()).isNotBlank();

        wireMock.verify(1, postRequestedFor(
                urlPathEqualTo("/chat/completions")));
    }

    @Test
    void shouldHandleOpenAiTimeoutDuringAgentOrchestration() {

        // Given
        wireMock.stubFor(post(urlPathEqualTo("/chat/completions"))
                .willReturn(aResponse()
                        .withFixedDelay(2000)
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("{}")));

        when(planningService.createPlan(anyString(), any()))
                .thenReturn(new AgentPlan(java.util.List.of(
                        new AgentTask(
                                "task-timeout",
                                "session-test",
                                "Donne-moi les informations de ma commande 123.",
                                IntentType.ORDER_STATUS,
                                "123",
                                null,
                                java.util.List.of(),
                                java.util.List.of()))));

        var request = new AgentRequest(
                "Donne-moi les informations de ma commande 123.",
                null);

        // When
        var start = System.nanoTime();
        var response = agentService.executeTask(request);
        var elapsed = java.time.Duration.ofNanos(System.nanoTime() - start);

        // Then
        assertThat(response.status())
                .isNotEqualTo(AgentResponse.Status.COMPLETED);

        assertThat(elapsed)
                .isLessThan(java.time.Duration.ofSeconds(5));

        wireMock.verify(1, postRequestedFor(
                urlPathEqualTo("/chat/completions")));
    }
}
