package ru.bridge360.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import ru.bridge360.db.Database;
import ru.bridge360.domain.Caller;
import ru.bridge360.domain.Role;
import ru.bridge360.domain.Vacancy;
import ru.bridge360.domain.VacancyStatus;
import ru.bridge360.http.ApiException;
import ru.bridge360.repository.CandidateRepository;
import ru.bridge360.repository.VacancyRepository;

import java.util.List;

public final class MatchingService {

    private final Database db;
    private final VacancyRepository vacancies;
    private final CandidateRepository candidates;

    public MatchingService(Database db, VacancyRepository vacancies, CandidateRepository candidates) {
        this.db = db;
        this.vacancies = vacancies;
        this.candidates = candidates;
    }

    public MatchingReport match(Caller caller, long vacancyId) {
        Access.requireRole(caller, Role.RECRUITER);
        return db.inTransaction(connection -> {
            Vacancy vacancy = vacancies.findById(connection, vacancyId)
                    .orElseThrow(() -> ApiException.notFound("Вакансия " + vacancyId + " не найдена"));
            if (vacancy.status() != VacancyStatus.OPEN) {
                throw ApiException.conflict("Подбор выполняется только для открытой вакансии; вакансия "
                        + vacancyId + " закрыта");
            }
            return new MatchingReport(vacancyId, Matching.rank(vacancy, candidates.findAll(connection)));
        });
    }

    public record MatchingReport(
            @JsonProperty("vacancy_id") long vacancyId,
            @JsonProperty("results") List<Matching.MatchResult> results) {
    }
}
