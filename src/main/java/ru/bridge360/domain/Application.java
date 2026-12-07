package ru.bridge360.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

public record Application(
        @JsonProperty("application_id") long id,
        @JsonProperty("vacancy_id") long vacancyId,
        @JsonProperty("candidate_id") long candidateId,
        @JsonProperty("status") ApplicationStatus status) {
}
