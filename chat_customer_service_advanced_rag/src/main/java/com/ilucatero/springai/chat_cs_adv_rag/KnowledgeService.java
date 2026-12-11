package com.ilucatero.springai.chat_cs_adv_rag;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

import com.ilucatero.springai.chat_cs_adv_rag.retrieval.HybridKnowledgeSearchService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeContextBuilder;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeQueryExpansionService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeRelevanceService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeRerankingService;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeSearchResult;
import com.ilucatero.springai.chat_cs_adv_rag.retrieval.KnowledgeContextCompressionService;

@Service
public class KnowledgeService {

    private static final double RERANKING_THRESHOLD = 0.025;

    private final HybridKnowledgeSearchService searchService;
    private final KnowledgeContextBuilder contextBuilder;
    private final KnowledgeRelevanceService relevanceService;
    private final KnowledgeRerankingService rerankingService;
    private final KnowledgeQueryExpansionService queryExpansionService;
    private final KnowledgeContextCompressionService compressionService;

    public KnowledgeService(
            HybridKnowledgeSearchService searchService,
            KnowledgeContextBuilder contextBuilder,
            KnowledgeRelevanceService relevanceService,
            KnowledgeRerankingService rerankingService,
            KnowledgeQueryExpansionService queryExpansionService,
            KnowledgeContextCompressionService compressionService) {

        this.searchService = searchService;
        this.contextBuilder = contextBuilder;
        this.relevanceService = relevanceService;
        this.rerankingService = rerankingService;
        this.queryExpansionService = queryExpansionService;
        this.compressionService = compressionService;
    }

    public String retrieveContext(String question) {

        // 1. Generate alternative queries
        List<String> queries = new ArrayList<>();
        queries.add(question);
        queries.addAll(queryExpansionService.expand(question));

        queries = queries.stream()
                .filter(query -> query != null && !query.isBlank())
                .distinct()
                .toList();

        // 2. Search with every query
        List<List<KnowledgeSearchResult>> allResults = queries.stream()
                .map(searchService::search)
                .toList();

        // 3. Merge and deduplicate results
        var searchResults = mergeResults(allResults);

        // 4. Conditional reranking
        var resultsToEvaluate = searchResults;

        if (!searchResults.isEmpty()
                && searchResults.get(0).score() < RERANKING_THRESHOLD) {
            resultsToEvaluate = rerankingService.rerank(question, searchResults);
        }

        // 5. Filter relevant documents
        var relevantResults = relevanceService.filterRelevant(question, resultsToEvaluate);

        // 6. Compress relevant documents
        var compressedResults = compressionService.compress(question, relevantResults);

        // 7. Build final context
        return contextBuilder.build(compressedResults);
    }

    /**
     * Fusionne les résultats provenant de plusieurs recherches
     * (question initiale et reformulations) en utilisant
     * l'algorithme Reciprocal Rank Fusion (RRF).
     *
     * OBJECTIF :
     * Lorsqu'on effectue plusieurs recherches, un même document
     * peut apparaître dans plusieurs listes, avec des positions
     * et des scores différents.
     *
     * Plutôt que de comparer directement les scores des différentes
     * recherches, RRF utilise le classement de chaque document.
     *
     * Un document bien classé dans plusieurs recherches obtient
     * ainsi un score de fusion plus élevé.
     *
     * ÉTAPES :
     *
     * 1. Parcourir chaque liste de résultats.
     * 2. Identifier chaque document de manière unique grâce à
     * sa source et à son contenu.
     * 3. Conserver une seule instance de chaque document.
     * 4. Calculer sa contribution RRF pour chaque apparition :
     *
     * contribution = 1 / (K + rang)
     *
     * K = constante de l'algorithme (60).
     * rang = position du document dans la liste, à partir de 1.
     *
     * 5. Additionner les contributions d'un même document.
     * 6. Trier les documents par score RRF décroissant.
     *
     * @param searchResults listes de résultats produites par les
     *                      différentes recherches hybrides.
     * @return liste fusionnée, dédupliquée et classée par score RRF.
     */
    @SuppressWarnings("null")
    private List<KnowledgeSearchResult> mergeResults(
            List<List<KnowledgeSearchResult>> searchResults) {

        // Constante RRF.
        // Elle réduit l'influence des différences entre les premières
        // positions et les positions suivantes dans chaque classement.
        final int RRF_K = 60;

        // Stocke un seul Document par clé unique.
        // La clé combine la source et le contenu pour éviter les doublons.
        Map<String, Document> documents = new LinkedHashMap<>();

        // Stocke le score RRF cumulé de chaque document.
        // Chaque apparition dans une recherche ajoute une contribution.
        Map<String, Double> rrfScores = new LinkedHashMap<>();

        // ÉTAPE 1 : parcourir les résultats de chaque recherche.
        for (var results : searchResults) {

            // ÉTAPE 2 : parcourir les documents dans leur ordre de classement.
            for (int index = 0; index < results.size(); index++) {

                var result = results.get(index);
                var document = result.document();

                // ÉTAPE 3 : construire une clé permettant d'identifier
                // le même document entre plusieurs recherches.
                //
                // On combine :
                // - la source du document (ex : return-policy.md)
                // - son contenu textuel.
                //
                // Cela évite de considérer deux occurrences du même
                // document comme deux documents différents.
                String source = String.valueOf(
                        document.getMetadata()
                                .getOrDefault("source", "unknown"));

                String key = source + "|" + document.getText();

                // ÉTAPE 4 : enregistrer le document uniquement
                // lors de sa première apparition.
                //
                // Si le document existe déjà, on conserve l'instance
                // déjà enregistrée. Son score RRF sera mis à jour séparément.
                documents.putIfAbsent(key, document);

                // ÉTAPE 5 : calculer le rang du document.
                //
                // Java utilise un index qui commence à 0.
                // RRF utilise un rang qui commence à 1.
                int rank = index + 1;

                // Calcul de la contribution RRF de cette apparition.
                //
                // Exemple :
                // rang 1 -> 1 / 61
                // rang 2 -> 1 / 62
                // rang 3 -> 1 / 63
                double contribution = 1.0 / (RRF_K + rank);

                // ÉTAPE 6 : cumuler les contributions.
                //
                // Si le document apparaît dans plusieurs recherches,
                // chacune de ses contributions est additionnée.
                //
                // Exemple :
                // apparition rang 1 : 1/61
                // apparition rang 1 : 1/61
                // apparition rang 2 : 1/62
                //
                // Score final = 2/61 + 1/62.
                rrfScores.merge(key, contribution, Double::sum);
            }
        }

        // ÉTAPE 7 : reconstruire la liste finale.
        //
        // Pour chaque document :
        // - récupérer son instance Document ;
        // - récupérer son score RRF cumulé ;
        // - créer un nouveau KnowledgeSearchResult.
        //
        // Les anciens scores de recherche ne sont plus utilisés :
        // le score retourné est désormais le score RRF.
        return rrfScores.entrySet().stream()

                // Classer les documents du meilleur score RRF
                // vers le moins bon.
                .sorted(Map.Entry.<String, Double>comparingByValue()
                        .reversed())

                // Reconstruire les objets KnowledgeSearchResult.
                .map(entry -> new KnowledgeSearchResult(
                        documents.get(entry.getKey()),
                        entry.getValue()))

                // Retourner la liste finale.
                .toList();
    }

}
