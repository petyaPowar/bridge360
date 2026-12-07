package ru.bridge360.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ApplicationWithCandidate(
        @JsonProperty("application_id") long id,
        @JsonProperty("vacancy_id") long vacancyId,
        @JsonProperty("status") ApplicationStatus status,
        @JsonProperty("candidate") Candidate candidate) {
}
