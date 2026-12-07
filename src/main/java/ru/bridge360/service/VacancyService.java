package ru.bridge360.service;

import ru.bridge360.db.Database;
import ru.bridge360.domain.ApplicationStatus;
import ru.bridge360.domain.ApplicationWithCandidate;
import ru.bridge360.domain.Caller;
import ru.bridge360.domain.Role;
import ru.bridge360.domain.Vacancy;
import ru.bridge360.domain.VacancyStatus;
import ru.bridge360.http.ApiException;
import ru.bridge360.repository.ApplicationRepository;
import ru.bridge360.repository.VacancyRepository;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;

public final class VacancyService {

    private final Database db;
    private final VacancyRepository vacancies;
    private final ApplicationRepository applications;

    public VacancyService(Database db, VacancyRepository vacancies, ApplicationRepository applications) {
        this.db = db;
        this.vacancies = vacancies;
        this.applications = applications;
    }

    public Vacancy create(Caller caller, String title, String specialization, int minExperienceYears,
                          BigDecimal salaryBudgetMax) {
        Access.requireRole(caller, Role.COMPANY);
        return db.inTransaction(connection -> vacancies.insert(connection, caller.companyId(), title,
                specialization, minExperienceYears, salaryBudgetMax));
    }

    public List<Vacancy> list(Caller caller) {
        return db.inTransaction(connection -> caller.isRecruiter()
                ? vacancies.findAll(connection)
                : vacancies.findByCompany(connection, caller.companyId()));
    }

    public Vacancy get(Caller caller, long vacancyId) {
        return db.inTransaction(connection -> accessible(connection, caller, vacancyId));
    }

    public List<ApplicationWithCandidate> applications(Caller caller, long vacancyId) {
        return db.inTransaction(connection -> {
            accessible(connection, caller, vacancyId);
            return applications.findByVacancy(connection, vacancyId);
        });
    }

    public Vacancy close(Caller caller, long vacancyId) {
        Access.requireRole(caller, Role.RECRUITER);
        return db.inTransaction(connection -> {
            Vacancy vacancy = vacancies.lockById(connection, vacancyId)
                    .orElseThrow(() -> notFound(vacancyId));
            if (vacancy.status() == VacancyStatus.CLOSED) {
                throw ApiException.conflict("Вакансия " + vacancyId + " уже закрыта");
            }
            if (!applications.hasStatus(connection, vacancyId, ApplicationStatus.STARTED)) {
                throw ApiException.conflict("Вакансию " + vacancyId
                        + " нельзя закрыть: нет кандидатуры в статусе started");
            }
            vacancies.updateStatus(connection, vacancyId, VacancyStatus.CLOSED);
            return vacancies.findById(connection, vacancyId).orElseThrow();
        });
    }

    public String exportApplicationsCsv(Caller caller, long vacancyId) {
        List<ApplicationWithCandidate> rows = applications(caller, vacancyId);
        StringBuilder csv = new StringBuilder("application_id,candidate_id,candidate_name,specialization,status\r\n");
        for (ApplicationWithCandidate row : rows) {
            csv.append(row.id()).append(',')
                    .append(row.candidate().id()).append(',')
                    .append(escape(row.candidate().name())).append(',')
                    .append(escape(row.candidate().specialization())).append(',')
                    .append(row.status().code()).append("\r\n");
        }
        return csv.toString();
    }

    private Vacancy accessible(Connection connection, Caller caller, long vacancyId) throws SQLException {
        Vacancy vacancy = vacancies.findById(connection, vacancyId).orElseThrow(() -> notFound(vacancyId));
        Access.requireVacancyAccess(caller, vacancy);
        return vacancy;
    }

    private static ApiException notFound(long vacancyId) {
        return ApiException.notFound("Вакансия " + vacancyId + " не найдена");
    }

    private static String escape(String value) {
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
