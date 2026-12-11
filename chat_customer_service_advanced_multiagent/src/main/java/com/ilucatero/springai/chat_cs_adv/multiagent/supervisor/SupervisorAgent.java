
package com.ilucatero.springai.chat_cs_adv.multiagent.supervisor;

import java.util.List;

import org.springframework.ai.chat.messages.Message;
import org.springframework.stereotype.Component;

import com.ilucatero.springai.chat_cs_adv.app.service.IntentService;
import com.ilucatero.springai.chat_cs_adv.multiagent.cancellation.CancellationAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.knowledge.KnowledgeAgent;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;
import com.ilucatero.springai.chat_cs_adv.multiagent.order.OrderAgent;

@Component
public class SupervisorAgent {

    private final IntentService intentService;
    private final OrderAgent orderAgent;
    private final KnowledgeAgent knowledgeAgent;
    private final CancellationAgent cancellationAgent;

    public SupervisorAgent(
            IntentService intentService,
            OrderAgent orderAgent,
            KnowledgeAgent knowledgeAgent,
            CancellationAgent cancellationAgent) {

        this.intentService = intentService;
        this.orderAgent = orderAgent;
        this.knowledgeAgent = knowledgeAgent;
        this.cancellationAgent = cancellationAgent;
    }

    /**
     * Compatibility method for callers that do not provide conversation history.
     */
    public AgentResult execute(String sessionId, String userMessage) {
        return execute(sessionId, userMessage, List.of());
    }

    /**
     * Analyzes the user request using the conversation history,
     * creates an agent task and delegates it to the appropriate specialist.
     */
    public AgentResult execute(String sessionId, String userMessage, List<Message> conversationHistory) {

        try {
            List<Message> history = conversationHistory == null
                    ? List.of()
                    : List.copyOf(conversationHistory);

            var userIntent = intentService.detectIntent(userMessage, history);

            var task = new AgentTask(
                    sessionId,
                    userMessage,
                    userIntent.intent(),
                    userIntent.orderId(),
                    userIntent.reason(),
                    history);

            return switch (userIntent.intent()) {
                case ORDER_STATUS -> orderAgent.execute(task);
                case GENERAL_QUESTION -> knowledgeAgent.execute(task);
                case CANCEL_ORDER -> cancellationAgent.execute(task);
            };

        } catch (Exception exception) {
            return new AgentResult(
                    "SupervisorAgent",
                    false,
                    null,
                    exception.getMessage(),
                    null);
        }
    }
}
