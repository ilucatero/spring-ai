package com.ilucatero.springai.chat_cs_adv.multiagent.cancellation;

import org.springframework.stereotype.Component;

import com.ilucatero.springai.chat_cs_adv.app.service.OrderCancellationWorkflowService;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentResult;
import com.ilucatero.springai.chat_cs_adv.multiagent.model.AgentTask;

@Component
public class CancellationAgent {

    private final OrderCancellationWorkflowService workflowService;

    public CancellationAgent(OrderCancellationWorkflowService workflowService) {
        this.workflowService = workflowService;
    }

    public AgentResult execute(AgentTask task) {

        String orderId = task.orderId();

        // 1. L'identifiant de commande est indispensable.
        if (orderId == null || orderId.isBlank()) {
            return new AgentResult(
                    "CancellationAgent",
                    true,
                    "Please provide the order ID you want to cancel.",
                    null,
                    null);
        }

        try {
            // 2. Démarre le workflow de demande d'annulation.
            // Aucune annulation n'est effectuée à cette étape.
            var context = workflowService.startCancellation(
                    orderId,
                    task.sessionId());

            // 3. Demande explicitement la confirmation du client.
            return new AgentResult(
                    "CancellationAgent",
                    true,
                    "Cancellation requires your confirmation for order "
                            + orderId
                            + ". Confirmation ID: "
                            + context.confirmationId(),
                    null,
                    context);

        } catch (IllegalStateException exception) {

            // 4. Cas fonctionnel : commande non annulable, par exemple.
            return new AgentResult(
                    "CancellationAgent",
                    true,
                    exception.getMessage(),
                    null,
                    null);

        } catch (Exception exception) {

            // 5. Erreur technique.
            return new AgentResult(
                    "CancellationAgent",
                    false,
                    null,
                    exception.getMessage(),
                    null);
        }
    }
}
