package ru.bridge360.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public record Candidate(
        @JsonProperty("candidate_id") long id,
        @JsonProperty("name") String name,
        @JsonProperty("specialization") String specialization,
        @JsonProperty("experience_years") int experienceYears,
        @JsonProperty("salary_expectation") BigDecimal salaryExpectation) {
}
