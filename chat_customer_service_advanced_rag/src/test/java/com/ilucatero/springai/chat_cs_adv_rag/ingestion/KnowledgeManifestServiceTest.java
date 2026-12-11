
package com.ilucatero.springai.chat_cs_adv_rag.ingestion;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.ResourcePatternResolver;

class KnowledgeManifestServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldCalculateStableFingerprints() throws Exception {
        ResourcePatternResolver resolver = mock(ResourcePatternResolver.class);

        Resource resource = mockResource(
                "return-policy.md", "Returns within 30 days");

        when(resolver.getResources("classpath*:knowledge/*.md"))
                .thenReturn(new Resource[] { resource });

        var service = new KnowledgeManifestService(resolver);

        var first = service.calculateFingerprints();
        var second = service.calculateFingerprints();

        assertEquals(first, second);
        assertTrue(first.containsKey("return-policy.md"));
        assertEquals(64, first.get("return-policy.md").length());
    }

    @Test
    void shouldDetectDocumentChanges() throws Exception {
        ResourcePatternResolver resolver = mock(ResourcePatternResolver.class);

        Resource original = mockResource(
                "return-policy.md", "Returns within 30 days");

        Resource modified = mockResource(
                "return-policy.md", "Returns within 60 days");

        when(resolver.getResources("classpath*:knowledge/*.md"))
                .thenReturn(
                        new Resource[] { original },
                        new Resource[] { modified });

        var service = new KnowledgeManifestService(resolver);

        var originalFingerprints = service.calculateFingerprints();
        var modifiedFingerprints = service.calculateFingerprints();

        assertNotEquals(originalFingerprints, modifiedFingerprints);
    }

    @Test
    void shouldSaveAndCompareManifest() {
        var service = new KnowledgeManifestService(mock(ResourcePatternResolver.class));

        File manifestFile = tempDir.resolve("knowledge-manifest.json").toFile();

        Map<String, String> fingerprints = Map.of(
                "return-policy.md", "abc123",
                "delivery-policy.md", "def456");

        service.save(fingerprints, manifestFile);

        assertTrue(manifestFile.exists());
        assertTrue(service.matches(fingerprints, manifestFile));

        assertFalse(service.matches(
                Map.of("return-policy.md", "changed"),
                manifestFile));
    }

    private Resource mockResource(String filename, String content) throws Exception {

        Resource resource = mock(Resource.class);

        when(resource.getFilename()).thenReturn(filename);
        when(resource.getInputStream()).thenAnswer(invocation -> new ByteArrayInputStream(
                content.getBytes(StandardCharsets.UTF_8)));

        return resource;
    }
}
