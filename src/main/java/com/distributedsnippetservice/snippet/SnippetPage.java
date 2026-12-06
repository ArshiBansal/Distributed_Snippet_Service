package com.distributedsnippetservice.snippet;

import java.io.Serializable;
import java.util.List;

public record SnippetPage(List<SnippetSummary> items, int page, int size, long total) implements Serializable {
    public SnippetPage {
        items = List.copyOf(items);
    }
}
