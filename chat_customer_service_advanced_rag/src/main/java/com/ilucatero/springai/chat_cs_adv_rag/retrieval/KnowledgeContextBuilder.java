package com.ilucatero.springai.chat_cs_adv_rag.retrieval;

import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

@Component
public class KnowledgeContextBuilder {

    public String buildContext(List<KnowledgeSearchResult> results) {

        if (results == null || results.isEmpty()) {
            return "";
        }

        return results.stream()
                .map(result -> {
                    var document = result.document();
                    var source = document.getMetadata().getOrDefault("source", "unknown");

                    return """
                            Source: %s
                            Content:
                            %s
                            """.formatted(source, document.getText());
                })
                .collect(Collectors.joining("\n---\n"));
    }
}
