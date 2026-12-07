package ru.bridge360.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;

public record Vacancy(
        @JsonProperty("vacancy_id") long id,
        @JsonProperty("company_id") long companyId,
        @JsonProperty("title") String title,
        @JsonProperty("specialization") String specialization,
        @JsonProperty("min_experience_years") int minExperienceYears,
        @JsonProperty("salary_budget_max") BigDecimal salaryBudgetMax,
        @JsonProperty("status") VacancyStatus status) {
}
