package com.distributedsnippetservice.snippet;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Component
public class ExpiredSnippetCleanup {
    private final SnippetRepository snippets;
    private final int batchSize;
    private final int maxBatches;

    public ExpiredSnippetCleanup(
            SnippetRepository snippets,
            @Value("${app.cleanup.batch-size:500}") int batchSize,
            @Value("${app.cleanup.max-batches:20}") int maxBatches) {
        if (batchSize < 1 || maxBatches < 1) {
            throw new IllegalArgumentException("Cleanup batch size and max batches must be positive.");
        }
        this.snippets = snippets;
        this.batchSize = batchSize;
        this.maxBatches = maxBatches;
    }

    @Scheduled(fixedDelayString = "${app.cleanup.interval:PT5M}")
    @Transactional
    public void deleteExpiredSnippets() {
        Instant now = Instant.now();
        for (int batch = 0; batch < maxBatches; batch++) {
            if (snippets.deleteExpiredBatch(now, batchSize) < batchSize) {
                return;
            }
        }
    }
}
