package com.ilucatero.springai.chat_cs_adv.config;

import com.ilucatero.springai.chat_cs_adv_rag.config.RagAllConfiguration;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

@Configuration
@Import({ RagAllConfiguration.class, })
public class RagModuleConfiguration {

}
