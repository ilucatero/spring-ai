package com.ilucatero.springai.chat_cs_adv.multiagent.order;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Component;

import com.ilucatero.springai.chat_cs_adv.app.model.OrderToolSet;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;

@Component
public class OrderAgent {

    private final ChatClient chatClient;
    private final OrderToolSet orderToolSet;

    public OrderAgent(ChatClient.Builder chatClientBuilder, OrderToolSet orderToolSet) {
        this.chatClient = chatClientBuilder.build();
        this.orderToolSet = orderToolSet;
    }

    public AgentResult execute(AgentTask task) {

        try {

            var response = chatClient
                    .prompt()
                    .system("""
                            You are an order management specialist.
                            Your responsibility is to answer questions
                            about customer orders.
                            RULES:
                            - Use the provided tools to retrieve order information.
                            - Never invent or assume order information.
                            - Never invent an order status or delivery date.
                            - If a tool fails, explain that the information
                              could not be retrieved.
                            - Never interpret a technical error as ORDER_NOT_FOUND.
                            - Never cancel an order.
                            - If the user requests cancellation,
                              indicate that this request must be handled
                              by the cancellation specialist.
                            """)
                    .messages(task.conversationHistory())
                    .user(task.userMessage())
                    .tools(orderToolSet.getTools())
                    .call()
                    .content();

            return new AgentResult(
                    "OrderAgent",
                    true,
                    response,
                    null,
                    null);

        } catch (Exception exception) {

            return new AgentResult(
                    "OrderAgent",
                    false,
                    null,
                    exception.getMessage(),
                    null);
        }
    }
}
