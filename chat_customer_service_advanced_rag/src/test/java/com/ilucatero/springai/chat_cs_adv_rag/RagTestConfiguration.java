package com.ilucatero.springai.chat_cs_adv_rag;

import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Import;

import com.ilucatero.springai.chat_cs_adv_rag.config.RagAllConfiguration;

@SpringBootConfiguration
@EnableAutoConfiguration
@Import({ RagAllConfiguration.class, })
public class RagTestConfiguration {
}
