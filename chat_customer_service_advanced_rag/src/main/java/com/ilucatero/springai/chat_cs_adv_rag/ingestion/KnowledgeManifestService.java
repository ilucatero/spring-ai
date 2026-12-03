package com.ilucatero.springai.chat_cs_adv_rag.ingestion;

import java.io.File;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.util.StreamUtils;

@Service
public class KnowledgeManifestService {

    private static final String KNOWLEDGE_PATTERN = "classpath*:knowledge/*.md";

    private final ResourcePatternResolver resourceResolver;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public KnowledgeManifestService(ResourcePatternResolver resourceResolver) {
        this.resourceResolver = resourceResolver;
    }

    public Map<String, String> calculateFingerprints() {
        try {
            Resource[] resources = resourceResolver.getResources(KNOWLEDGE_PATTERN);

            if (resources.length == 0) {
                throw new IllegalStateException("No knowledge documents found");
            }

            Map<String, String> fingerprints = new LinkedHashMap<>();

            var sortedResources = java.util.Arrays.stream(resources)
                    .sorted(Comparator.comparing(
                            resource -> resource.getFilename() == null
                                    ? ""
                                    : resource.getFilename()))
                    .toList();

            for (Resource resource : sortedResources) {
                String filename = resource.getFilename();

                if (filename == null) {
                    throw new IllegalStateException("Knowledge document has no filename");
                }

                fingerprints.put(filename, calculateFingerprint(resource));
            }

            return fingerprints;

        } catch (IOException e) {
            throw new IllegalStateException("Unable to calculate knowledge fingerprints", e);
        }
    }

    private String calculateFingerprint(Resource resource) {
        try {
            byte[] content = StreamUtils.copyToByteArray(resource.getInputStream());

            byte[] hash = MessageDigest.getInstance("SHA-256").digest(content);

            return HexFormat.of().formatHex(hash);

        } catch (IOException | NoSuchAlgorithmException e) {
            throw new IllegalStateException("Unable to fingerprint " + resource.getFilename(), e);
        }
    }

    public boolean matches(Map<String, String> currentFingerprints, File manifestFile) {

        if (!manifestFile.exists()) {
            return false;
        }

        try {
            Map<String, String> storedFingerprints = objectMapper.readValue(
                    manifestFile,
                    new TypeReference<Map<String, String>>() {
                    });

            return currentFingerprints.equals(storedFingerprints);

        } catch (IOException e) {
            // Manifest absent ou invalide : il faudra reconstruire l'index.
            return false;
        }
    }

    public void save(Map<String, String> fingerprints, File manifestFile) {

        try {
            File parent = manifestFile.getParentFile();

            if (parent != null) {
                parent.mkdirs();
            }

            objectMapper.writerWithDefaultPrettyPrinter()
                    .writeValue(manifestFile, fingerprints);

        } catch (IOException e) {
            throw new IllegalStateException("Unable to save knowledge manifest", e);
        }
    }
}
