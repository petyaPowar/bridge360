package ru.bridge360.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ChecklistItem(
        @JsonProperty("item_id") long id,
        @JsonProperty("application_id") long applicationId,
        @JsonProperty("item_name") String itemName,
        @JsonProperty("completed") boolean completed) {
}
