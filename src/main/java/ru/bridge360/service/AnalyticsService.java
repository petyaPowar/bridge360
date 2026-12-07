package ru.bridge360.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import ru.bridge360.db.Database;
import ru.bridge360.domain.ApplicationStatus;
import ru.bridge360.domain.Caller;
import ru.bridge360.domain.VacancyStatus;
import ru.bridge360.repository.AnalyticsRepository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AnalyticsService {

    private final Database db;
    private final AnalyticsRepository analytics;

    public AnalyticsService(Database db, AnalyticsRepository analytics) {
        this.db = db;
        this.analytics = analytics;
    }

    public Summary summary(Caller caller) {
        Long companyId = caller.isCompany() ? caller.companyId() : null;
        return db.inTransaction(connection -> {
            Map<String, Long> vacancyCounts = analytics.vacancyStatusCounts(connection, companyId);
            Map<String, Long> applicationCounts = analytics.applicationStatusCounts(connection, companyId);
            Map<String, Long> vacancies = new LinkedHashMap<>();
            for (VacancyStatus status : VacancyStatus.values()) {
                vacancies.put(status.code(), vacancyCounts.getOrDefault(status.code(), 0L));
            }
            Map<String, Long> applications = new LinkedHashMap<>();
            for (ApplicationStatus status : ApplicationStatus.values()) {
                applications.put(status.code(), applicationCounts.getOrDefault(status.code(), 0L));
            }
            return new Summary(vacancies, applications);
        });
    }

    public List<VacancyApplications> applicationsPerVacancy(Caller caller) {
        Long companyId = caller.isCompany() ? caller.companyId() : null;
        return db.inTransaction(connection -> analytics.applicationsPerVacancy(connection, companyId).stream()
                .map(row -> new VacancyApplications(row.vacancyId(), row.companyId(), row.title(), row.status(),
                        row.count()))
                .toList());
    }

    public record Summary(
            @JsonProperty("vacancies") Map<String, Long> vacancies,
            @JsonProperty("applications") Map<String, Long> applications) {
    }

    public record VacancyApplications(
            @JsonProperty("vacancy_id") long vacancyId,
            @JsonProperty("company_id") long companyId,
            @JsonProperty("title") String title,
            @JsonProperty("status") String status,
            @JsonProperty("applications_count") long applicationsCount) {
    }
}
