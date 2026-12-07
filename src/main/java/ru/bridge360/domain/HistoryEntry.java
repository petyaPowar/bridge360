package ru.bridge360.domain;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

public record HistoryEntry(
        @JsonProperty("from_status") ApplicationStatus fromStatus,
        @JsonProperty("to_status") ApplicationStatus toStatus,
        @JsonProperty("actor_role") String actorRole,
        @JsonInclude(JsonInclude.Include.NON_NULL) @JsonProperty("reason") String reason,
        @JsonProperty("changed_at") String changedAt) {
}
