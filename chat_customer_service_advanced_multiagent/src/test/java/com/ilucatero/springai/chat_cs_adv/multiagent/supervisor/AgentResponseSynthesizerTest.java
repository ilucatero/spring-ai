package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.client.ChatClient;

import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AgentResponseSynthesizerTest {

    @Mock
    private ChatClient.Builder chatClientBuilder;
    @Mock
    private ChatClient chatClient;

    private AgentResponseSynthesizer synthesizer;

    @BeforeEach
    void setUp() {
        when(chatClientBuilder.build()).thenReturn(chatClient);
        synthesizer = new AgentResponseSynthesizer(chatClientBuilder);
    }

    @Test
    void shouldSynthesizeResponsesFromMultipleAgents() {

        // Given
        var promptSpec = mock(ChatClient.ChatClientRequestSpec.class);
        var callResponse = mock(ChatClient.CallResponseSpec.class);

        when(chatClient.prompt()).thenReturn(promptSpec);
        when(promptSpec.system(anyString())).thenReturn(promptSpec);
        when(promptSpec.user(anyString())).thenReturn(promptSpec);
        when(promptSpec.call()).thenReturn(callResponse);
        when(callResponse.content()).thenReturn(
                "Order 123 has been shipped. Returns are accepted within 30 days.");

        var agentResults = List.of(
                new AgentResult(
                        "OrderAgent",
                        true,
                        "Order 123 is shipped.",
                        null,
                        null),
                new AgentResult(
                        "KnowledgeAgent",
                        true,
                        "Customers have 30 days to return products.",
                        null,
                        null));

        String userMessage =
                "What is the status of order 123 and what is your return policy?";

        // When
        String response = synthesizer.synthesize(userMessage, agentResults);

        // Then
        assertThat(response)
                .contains("Order 123")
                .contains("30 days");

        ArgumentCaptor<String> systemPromptCaptor =
                ArgumentCaptor.forClass(String.class);

        ArgumentCaptor<String> userMessageCaptor =
                ArgumentCaptor.forClass(String.class);

        verify(promptSpec).system(systemPromptCaptor.capture());
        verify(promptSpec).user(userMessageCaptor.capture());

        assertThat(systemPromptCaptor.getValue())
                .contains("OrderAgent")
                .contains("KnowledgeAgent")
                .contains("Order 123 is shipped.")
                .contains("Customers have 30 days to return products.");

        assertThat(userMessageCaptor.getValue()).isEqualTo(userMessage);
    }
}
