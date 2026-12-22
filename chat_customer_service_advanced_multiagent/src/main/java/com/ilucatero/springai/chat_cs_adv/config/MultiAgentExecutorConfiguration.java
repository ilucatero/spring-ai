package com.ilucatero.springai.chat_cs_adv.config;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class MultiAgentExecutorConfiguration {

    @Bean(destroyMethod = "shutdown")
    public ExecutorService multiAgentExecutor() {
        return Executors.newFixedThreadPool(3);
    }
}
