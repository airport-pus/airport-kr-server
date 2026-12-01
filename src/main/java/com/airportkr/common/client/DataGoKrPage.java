package com.airportkr.common.client;

import tools.jackson.databind.JsonNode;

import java.util.List;

public record DataGoKrPage(
    JsonNode body,
    List<JsonNode> items,
    int totalCount
) {
}
