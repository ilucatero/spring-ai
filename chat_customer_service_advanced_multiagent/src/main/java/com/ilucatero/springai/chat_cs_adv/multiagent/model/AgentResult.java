package com.ilucatero.springai.chat_cs_adv.multiagent.model;

public record AgentResult(
        String agentName,
        boolean success,
        String response,
        String error,
        Object data
) {}
