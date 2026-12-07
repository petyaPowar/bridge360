package ru.bridge360.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import ru.bridge360.db.Database;
import ru.bridge360.domain.Caller;
import ru.bridge360.domain.ChecklistItem;
import ru.bridge360.domain.Role;
import ru.bridge360.http.ApiException;
import ru.bridge360.repository.ApplicationRepository;
import ru.bridge360.repository.ChecklistRepository;

import java.util.List;

public final class ChecklistService {

    private final Database db;
    private final ApplicationRepository applications;
    private final ChecklistRepository checklist;

    public ChecklistService(Database db, ApplicationRepository applications, ChecklistRepository checklist) {
        this.db = db;
        this.applications = applications;
        this.checklist = checklist;
    }

    public Checklist get(Caller caller, long applicationId) {
        Access.requireRole(caller, Role.RECRUITER);
        return db.inTransaction(connection -> {
            if (applications.findById(connection, applicationId).isEmpty()) {
                throw ApiException.notFound("Кандидатура " + applicationId + " не найдена");
            }
            return new Checklist(applicationId, checklist.findByApplication(connection, applicationId));
        });
    }

    public ChecklistItem complete(Caller caller, long applicationId, long itemId) {
        Access.requireRole(caller, Role.RECRUITER);
        return db.inTransaction(connection -> {
            if (applications.findById(connection, applicationId).isEmpty()) {
                throw ApiException.notFound("Кандидатура " + applicationId + " не найдена");
            }
            ChecklistItem item = checklist.findItem(connection, applicationId, itemId)
                    .orElseThrow(() -> ApiException.notFound("Пункт " + itemId
                            + " не найден в чек-листе кандидатуры " + applicationId));
            if (!item.completed()) {
                checklist.markCompleted(connection, itemId);
            }
            return new ChecklistItem(item.id(), item.applicationId(), item.itemName(), true);
        });
    }

    public record Checklist(
            @JsonProperty("application_id") long applicationId,
            @JsonProperty("items") List<ChecklistItem> items) {
    }
}
