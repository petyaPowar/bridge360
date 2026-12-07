package ru.bridge360.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import ru.bridge360.db.Database;
import ru.bridge360.domain.Application;
import ru.bridge360.domain.ApplicationStatus;
import ru.bridge360.domain.Caller;
import ru.bridge360.domain.ChecklistItem;
import ru.bridge360.domain.HistoryEntry;
import ru.bridge360.domain.Role;
import ru.bridge360.domain.Vacancy;
import ru.bridge360.domain.VacancyStatus;
import ru.bridge360.http.ApiException;
import ru.bridge360.repository.ApplicationRepository;
import ru.bridge360.repository.CandidateRepository;
import ru.bridge360.repository.ChecklistRepository;
import ru.bridge360.repository.HistoryRepository;
import ru.bridge360.repository.VacancyRepository;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

public final class ApplicationService {

    public static final List<String> CHECKLIST_TEMPLATE =
            List.of("Разрешение на работу", "Виза", "Жильё", "Первичное обустройство");

    private final Database db;
    private final VacancyRepository vacancies;
    private final CandidateRepository candidates;
    private final ApplicationRepository applications;
    private final HistoryRepository history;
    private final ChecklistRepository checklist;
    private final Clock clock;

    public ApplicationService(Database db, VacancyRepository vacancies, CandidateRepository candidates,
                              ApplicationRepository applications, HistoryRepository history,
                              ChecklistRepository checklist, Clock clock) {
        this.db = db;
        this.vacancies = vacancies;
        this.candidates = candidates;
        this.applications = applications;
        this.history = history;
        this.checklist = checklist;
        this.clock = clock;
    }

    public Application propose(Caller caller, long vacancyId, long candidateId) {
        Access.requireRole(caller, Role.RECRUITER);
        return db.inTransaction(connection -> {
            Vacancy vacancy = vacancies.lockById(connection, vacancyId)
                    .orElseThrow(() -> ApiException.notFound("Вакансия " + vacancyId + " не найдена"));
            if (candidates.findById(connection, candidateId).isEmpty()) {
                throw ApiException.notFound("Кандидат " + candidateId + " не найден");
            }
            if (vacancy.status() != VacancyStatus.OPEN) {
                throw ApiException.conflict("Вакансия " + vacancyId + " закрыта: новые предложения запрещены");
            }
            if (applications.existsPair(connection, vacancyId, candidateId)) {
                throw duplicate(vacancyId, candidateId);
            }
            Application created = applications.insertIfAbsent(connection, vacancyId, candidateId)
                    .orElseThrow(() -> duplicate(vacancyId, candidateId));
            history.insert(connection, created.id(), null, ApplicationStatus.PROPOSED, Role.RECRUITER, null, now());
            return created;
        });
    }

    public Application accept(Caller caller, long applicationId) {
        return transition(caller, applicationId, Role.COMPANY, ApplicationStatus.PROPOSED,
                ApplicationStatus.ACCEPTED, null).application();
    }

    public Application reject(Caller caller, long applicationId, String reason) {
        return transition(caller, applicationId, Role.COMPANY, ApplicationStatus.PROPOSED,
                ApplicationStatus.REJECTED, reason).application();
    }

    public OfferConfirmation confirmOffer(Caller caller, long applicationId) {
        TransitionResult result = transition(caller, applicationId, Role.COMPANY, ApplicationStatus.ACCEPTED,
                ApplicationStatus.OFFER_CONFIRMED, null);
        return new OfferConfirmation(result.application(), result.checklist());
    }

    public Application start(Caller caller, long applicationId) {
        return transition(caller, applicationId, Role.RECRUITER, ApplicationStatus.OFFER_CONFIRMED,
                ApplicationStatus.STARTED, null).application();
    }

    public List<HistoryEntry> history(Caller caller, long applicationId) {
        return db.inTransaction(connection -> {
            Application application = find(connection, applicationId);
            Vacancy vacancy = vacancies.findById(connection, application.vacancyId()).orElseThrow();
            Access.requireVacancyAccess(caller, vacancy);
            return history.findByApplication(connection, applicationId);
        });
    }

    private TransitionResult transition(Caller caller, long applicationId, Role actor, ApplicationStatus from,
                                        ApplicationStatus to, String reason) {
        Access.requireRole(caller, actor);
        return db.inTransaction(connection -> {
            Application current = find(connection, applicationId);
            Vacancy vacancy = vacancies.lockById(connection, current.vacancyId()).orElseThrow();
            Access.requireVacancyAccess(caller, vacancy);
            Application locked = applications.lockById(connection, applicationId).orElseThrow();
            if (vacancy.status() == VacancyStatus.CLOSED) {
                throw ApiException.conflict("Вакансия " + vacancy.id()
                        + " закрыта: изменение статусов кандидатур запрещено");
            }
            if (locked.status() != from) {
                throw ApiException.conflict("Недопустимый переход: кандидатура " + applicationId + " в статусе "
                        + locked.status().code() + ", для перехода в " + to.code() + " требуется статус "
                        + from.code());
            }
            if (to == ApplicationStatus.REJECTED && reason == null) {
                throw ApiException.badRequest("Для отклонения обязательна непустая причина (reason)");
            }
            applications.updateStatus(connection, applicationId, to);
            history.insert(connection, applicationId, from, to, actor, reason, now());
            List<ChecklistItem> items = List.of();
            if (to == ApplicationStatus.OFFER_CONFIRMED) {
                checklist.insertItems(connection, applicationId, CHECKLIST_TEMPLATE);
                items = checklist.findByApplication(connection, applicationId);
            }
            Application updated = new Application(locked.id(), locked.vacancyId(), locked.candidateId(), to);
            return new TransitionResult(updated, items);
        });
    }

    private Application find(Connection connection, long applicationId) throws SQLException {
        return applications.findById(connection, applicationId)
                .orElseThrow(() -> ApiException.notFound("Кандидатура " + applicationId + " не найдена"));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MILLIS);
    }

    private static ApiException duplicate(long vacancyId, long candidateId) {
        return ApiException.conflict("Кандидат " + candidateId + " уже предлагался на вакансию " + vacancyId);
    }

    private record TransitionResult(Application application, List<ChecklistItem> checklist) {
    }

    public record OfferConfirmation(
            @JsonProperty("application") Application application,
            @JsonProperty("relocation_checklist") List<ChecklistItem> checklist) {
    }
}
