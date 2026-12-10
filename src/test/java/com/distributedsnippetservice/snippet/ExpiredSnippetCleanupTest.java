package com.distributedsnippetservice.snippet;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExpiredSnippetCleanupTest {
    @Test
    void deletesExpiredRowsInBatchesAndStopsAtTheFirstPartialBatch() {
        SnippetRepository snippets = mock(SnippetRepository.class);
        when(snippets.deleteExpiredBatch(any(Instant.class), eq(2))).thenReturn(2, 1);
        ExpiredSnippetCleanup cleanup = new ExpiredSnippetCleanup(snippets, 2, 10);

        cleanup.deleteExpiredSnippets();

        verify(snippets, times(2)).deleteExpiredBatch(any(Instant.class), eq(2));
    }

    @Test
    void capsWorkPerScheduledRunWhenEveryBatchIsFull() {
        SnippetRepository snippets = mock(SnippetRepository.class);
        when(snippets.deleteExpiredBatch(any(Instant.class), eq(3))).thenReturn(3);
        ExpiredSnippetCleanup cleanup = new ExpiredSnippetCleanup(snippets, 3, 2);

        cleanup.deleteExpiredSnippets();

        verify(snippets, times(2)).deleteExpiredBatch(any(Instant.class), eq(3));
    }
}
