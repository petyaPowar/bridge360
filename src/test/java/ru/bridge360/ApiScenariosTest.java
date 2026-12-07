package ru.bridge360;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.bridge360.db.Database;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static ru.bridge360.ApiClient.C1;
import static ru.bridge360.ApiClient.C2;
import static ru.bridge360.ApiClient.RECRUITER;

class ApiScenariosTest {

    @TempDir
    Path tempDir;

    private String jdbcUrl;
    private App app;
    private ApiClient api;
    private long v1;
    private long v2;
    private long k1;
    private long k2;
    private long k3;
    private OffsetDateTime testStartedAt;

    @BeforeEach
    void startWithTrainingData() throws IOException {
        testStartedAt = OffsetDateTime.now().truncatedTo(ChronoUnit.MILLIS);
        jdbcUrl = Database.fileUrl(tempDir.resolve("bridge360").toString());
        startApp();
        v1 = api.post("/api/vacancies", vacancyJson("Java-разработчик", "Java", 3, "200000"), C1).id("vacancy_id");
        v2 = api.post("/api/vacancies", vacancyJson("QA-инженер", "QA", 2, "150000"), C2).id("vacancy_id");
        k1 = api.post("/api/candidates", candidateJson("Иван", "Java", 4, "180000"), RECRUITER).id("candidate_id");
        k2 = api.post("/api/candidates", candidateJson("Анна", "Java", 1, "190000"), RECRUITER).id("candidate_id");
        k3 = api.post("/api/candidates", candidateJson("Олег", "QA", 1, "230000"), RECRUITER).id("candidate_id");
    }

    @AfterEach
    void stop() {
        if (app != null) {
            app.close();
        }
    }

    @Test
    @DisplayName("1. Создание вакансии и кандидата с проверкой обязательных полей")
    void createVacancyAndCandidate() {
        ApiClient.Result vacancy = api.post("/api/vacancies",
                vacancyJson("Аналитик", "Analytics", 0, "100000.50"), C1);
        assertEquals(201, vacancy.status());
        JsonNode body = vacancy.json();
        assertEquals("open", body.get("status").asText());
        assertEquals(1, body.get("company_id").asLong());
        assertEquals("100000.5", body.get("salary_budget_max").asText());
        long vacancyId = body.get("vacancy_id").asLong();
        assertEquals("Аналитик", api.get("/api/vacancies/" + vacancyId, C1).json().get("title").asText());

        ApiClient.Result candidate = api.post("/api/candidates", candidateJson("Мария", "Analytics", 2, "90000"),
                RECRUITER);
        assertEquals(201, candidate.status());
        long candidateId = candidate.id("candidate_id");
        assertTrue(candidateId != k1 && candidateId != k2 && candidateId != k3);
        JsonNode card = api.get("/api/candidates/" + candidateId, RECRUITER).json();
        assertEquals("Мария", card.get("name").asText());
        assertEquals(2, card.get("experience_years").asInt());

        ApiClient.Result invalid = api.post("/api/vacancies", "{\"title\":\" \"}", C1);
        assertEquals(400, invalid.status());
        assertEquals(4, invalid.json().get("details").size());
        assertEquals(3, scalar("SELECT COUNT(*) FROM vacancy"));
    }

    @Test
    @DisplayName("2. Подбор по V1 и V2: баллы, объяснения, сортировка")
    void matchingForTrainingVacancies() {
        ApiClient.Result forV1 = api.get("/api/vacancies/" + v1 + "/matches", RECRUITER);
        assertEquals(200, forV1.status());
        assertEquals(List.of(k1, k2, k3), forV1.ids("results", "candidate_id"));
        assertEquals(List.of(3, 2, 0), scores(forV1.json()));
        for (JsonNode result : forV1.json().get("results")) {
            assertEquals(3, result.get("criteria").size());
            for (JsonNode criterion : result.get("criteria")) {
                assertFalse(criterion.get("explanation").asText().isBlank());
            }
        }
        JsonNode anna = forV1.json().get("results").get(1).get("criteria");
        assertTrue(anna.get(0).get("matched").asBoolean());
        assertTrue(anna.get(0).get("explanation").asText().contains("совпадает"));
        assertFalse(anna.get(1).get("matched").asBoolean());
        assertTrue(anna.get(1).get("explanation").asText().contains("опыта недостаточно"));
        assertTrue(anna.get(2).get("matched").asBoolean());
        assertTrue(anna.get(2).get("explanation").asText().contains("не превышают"));
        JsonNode oleg = forV1.json().get("results").get(2).get("criteria");
        assertTrue(oleg.get(0).get("explanation").asText().contains("не совпадает"));
        assertTrue(oleg.get(2).get("explanation").asText().contains("превышают бюджет"));

        ApiClient.Result forV2 = api.get("/api/vacancies/" + v2 + "/matches", RECRUITER);
        assertEquals(List.of(k1, k3, k2), forV2.ids("results", "candidate_id"));
        assertEquals(List.of(1, 1, 0), scores(forV2.json()));

        assertEquals(403, api.get("/api/vacancies/" + v1 + "/matches", C1).status());
        assertEquals(404, api.get("/api/vacancies/999/matches", RECRUITER).status());
    }

    @Test
    @DisplayName("3. Предложение кандидатуры и просмотр предложений компанией")
    void proposeCandidate() {
        ApiClient.Result proposed = propose(v1, k1);
        assertEquals(201, proposed.status());
        assertEquals("proposed", proposed.json().get("status").asText());
        long applicationId = proposed.id("application_id");

        ApiClient.Result list = api.get("/api/vacancies/" + v1 + "/applications", C1);
        assertEquals(200, list.status());
        JsonNode first = list.json().get(0);
        assertEquals(applicationId, first.get("application_id").asLong());
        assertEquals("proposed", first.get("status").asText());
        assertEquals(k1, first.get("candidate").get("candidate_id").asLong());

        JsonNode history = api.get("/api/applications/" + applicationId + "/history", RECRUITER).json();
        assertEquals(1, history.size());
        assertTrue(history.get(0).get("from_status").isNull());
        assertEquals("proposed", history.get(0).get("to_status").asText());
        assertEquals("recruiter", history.get(0).get("actor_role").asText());
        assertFalse(history.get(0).get("changed_at").asText().isBlank());
    }

    @Test
    @DisplayName("4. Отклонение предложения с обязательной причиной")
    void rejectProposal() {
        long applicationId = propose(v1, k1).id("application_id");

        assertEquals(400, api.post("/api/applications/" + applicationId + "/reject", "{}", C1).status());
        assertEquals(400, api.post("/api/applications/" + applicationId + "/reject", "{\"reason\":\"   \"}", C1)
                .status());
        assertEquals(400, api.post("/api/applications/" + applicationId + "/reject", null, C1).status());
        assertEquals("proposed", applicationStatus(applicationId));
        assertEquals(1, historyCount(applicationId));

        ApiClient.Result rejected = api.post("/api/applications/" + applicationId + "/reject",
                "{\"reason\":\"Недостаточно опыта с Kafka\"}", C1);
        assertEquals(200, rejected.status());
        assertEquals("rejected", rejected.json().get("status").asText());

        JsonNode history = api.get("/api/applications/" + applicationId + "/history", C1).json();
        assertEquals(2, history.size());
        JsonNode last = history.get(1);
        assertEquals("proposed", last.get("from_status").asText());
        assertEquals("rejected", last.get("to_status").asText());
        assertEquals("company", last.get("actor_role").asText());
        assertEquals("Недостаточно опыта с Kafka", last.get("reason").asText());

        assertEquals(409, api.post("/api/applications/" + applicationId + "/accept", null, C1).status());
        assertEquals(409, api.post("/api/applications/" + applicationId + "/reject",
                "{\"reason\":\"Повтор\"}", C1).status());
        assertEquals("rejected", applicationStatus(applicationId));
        assertEquals(2, historyCount(applicationId));
    }

    @Test
    @DisplayName("5. Недопустимый переход proposed -> offer_confirmed")
    void invalidTransition() {
        long applicationId = propose(v1, k1).id("application_id");

        ApiClient.Result result = api.post("/api/applications/" + applicationId + "/confirm-offer", null, C1);
        assertEquals(409, result.status());
        assertTrue(result.json().get("error").asText().contains("proposed"));
        assertEquals(409, api.post("/api/applications/" + applicationId + "/start", null, RECRUITER).status());

        assertEquals("proposed", applicationStatus(applicationId));
        assertEquals(1, historyCount(applicationId));
        assertEquals(0, checklistCount(applicationId));
    }

    @Test
    @DisplayName("6. Принятие, подтверждение офера, чек-лист и повторное подтверждение")
    void acceptAndConfirmOffer() {
        long applicationId = propose(v1, k2).id("application_id");
        ApiClient.Result accepted = api.post("/api/applications/" + applicationId + "/accept", null, C1);
        assertEquals(200, accepted.status());
        assertEquals("accepted", accepted.json().get("status").asText());

        ApiClient.Result confirmed = api.post("/api/applications/" + applicationId + "/confirm-offer", null, C1);
        assertEquals(200, confirmed.status());
        assertEquals("offer_confirmed", confirmed.json().get("application").get("status").asText());
        JsonNode items = confirmed.json().get("relocation_checklist");
        assertEquals(4, items.size());
        assertEquals("Разрешение на работу", items.get(0).get("item_name").asText());
        assertEquals("Виза", items.get(1).get("item_name").asText());
        assertEquals("Жильё", items.get(2).get("item_name").asText());
        assertEquals("Первичное обустройство", items.get(3).get("item_name").asText());
        items.forEach(item -> assertFalse(item.get("completed").asBoolean()));

        ApiClient.Result repeated = api.post("/api/applications/" + applicationId + "/confirm-offer", null, C1);
        assertEquals(409, repeated.status());
        assertEquals("offer_confirmed", applicationStatus(applicationId));
        assertEquals(3, historyCount(applicationId));
        assertEquals(4, checklistCount(applicationId));

        JsonNode history = api.get("/api/applications/" + applicationId + "/history", C1).json();
        assertEquals("accepted", history.get(1).get("to_status").asText());
        assertEquals("offer_confirmed", history.get(2).get("to_status").asText());
    }

    @Test
    @DisplayName("7. Отметка пунктов чек-листа и повторная отметка")
    void checklistMarks() {
        long applicationId = confirmedApplication(v1, k1);
        JsonNode checklist = api.get("/api/applications/" + applicationId + "/checklist", RECRUITER).json();
        long visaId = checklist.get("items").get(1).get("item_id").asLong();

        ApiClient.Result marked = api.post(
                "/api/applications/" + applicationId + "/checklist/" + visaId + "/complete", null, RECRUITER);
        assertEquals(200, marked.status());
        assertTrue(marked.json().get("completed").asBoolean());
        ApiClient.Result repeated = api.post(
                "/api/applications/" + applicationId + "/checklist/" + visaId + "/complete", null, RECRUITER);
        assertEquals(200, repeated.status());
        assertEquals(4, checklistCount(applicationId));
        assertEquals(1, scalar("SELECT COUNT(*) FROM relocation_item WHERE application_id = ? AND completed",
                applicationId));

        assertEquals(404, api.post("/api/applications/" + applicationId + "/checklist/999/complete", null,
                RECRUITER).status());
        long otherApplication = propose(v1, k2).id("application_id");
        assertEquals(404, api.post("/api/applications/" + otherApplication + "/checklist/" + visaId + "/complete",
                null, RECRUITER).status());
        assertEquals(0, api.get("/api/applications/" + otherApplication + "/checklist", RECRUITER).json()
                .get("items").size());

        assertEquals(403, api.get("/api/applications/" + applicationId + "/checklist", C1).status());
        assertEquals(403, api.post("/api/applications/" + applicationId + "/checklist/" + visaId + "/complete",
                null, C1).status());
    }

    @Test
    @DisplayName("8. Выход на работу, закрытие вакансии и запреты после закрытия")
    void startAndCloseVacancy() {
        long k4 = api.post("/api/candidates", candidateJson("Мария", "Java", 5, "195000"), RECRUITER)
                .id("candidate_id");
        long k5 = api.post("/api/candidates", candidateJson("Пётр", "Java", 3, "150000"), RECRUITER)
                .id("candidate_id");
        long hired = confirmedApplication(v1, k1);
        long pending = propose(v1, k2).id("application_id");
        long accepted = propose(v1, k3).id("application_id");
        assertEquals(200, api.post("/api/applications/" + accepted + "/accept", null, C1).status());
        long confirmed = confirmedApplication(v1, k4);

        ApiClient.Result started = api.post("/api/applications/" + hired + "/start", null, RECRUITER);
        assertEquals(200, started.status());
        assertEquals("started", started.json().get("status").asText());
        JsonNode history = api.get("/api/applications/" + hired + "/history", RECRUITER).json();
        JsonNode last = history.get(history.size() - 1);
        assertEquals("offer_confirmed", last.get("from_status").asText());
        assertEquals("started", last.get("to_status").asText());
        assertEquals("recruiter", last.get("actor_role").asText());
        OffsetDateTime previous = OffsetDateTime.parse(history.get(0).get("changed_at").asText());
        assertFalse(previous.isBefore(testStartedAt));
        for (JsonNode entry : history) {
            OffsetDateTime changedAt = OffsetDateTime.parse(entry.get("changed_at").asText());
            assertFalse(changedAt.isBefore(previous));
            previous = changedAt;
        }
        assertFalse(previous.isAfter(OffsetDateTime.now()));

        ApiClient.Result closed = api.post("/api/vacancies/" + v1 + "/close", null, RECRUITER);
        assertEquals(200, closed.status());
        assertEquals("closed", closed.json().get("status").asText());
        assertEquals(409, api.post("/api/vacancies/" + v1 + "/close", null, RECRUITER).status());

        ApiClient.Result lateProposal = propose(v1, k5);
        assertEquals(409, lateProposal.status());
        assertTrue(lateProposal.json().get("error").asText().contains("закрыта"));
        assertEquals(409, api.post("/api/applications/" + pending + "/accept", null, C1).status());
        assertEquals(409, api.post("/api/applications/" + pending + "/reject", "{\"reason\":\"Закрыта\"}", C1)
                .status());
        assertEquals(409, api.post("/api/applications/" + accepted + "/confirm-offer", null, C1).status());
        assertEquals(409, api.post("/api/applications/" + confirmed + "/start", null, RECRUITER).status());
        assertEquals(409, api.get("/api/vacancies/" + v1 + "/matches", RECRUITER).status());
        assertEquals("proposed", applicationStatus(pending));
        assertEquals("accepted", applicationStatus(accepted));
        assertEquals("offer_confirmed", applicationStatus(confirmed));
        assertEquals("started", applicationStatus(hired));
        assertEquals(4, scalar("SELECT COUNT(*) FROM application WHERE vacancy_id = ?", v1));
        assertEquals(1, historyCount(pending));
        assertEquals(2, historyCount(accepted));
        assertEquals(0, checklistCount(accepted));
        assertEquals(3, historyCount(confirmed));

        long itemId = api.get("/api/applications/" + hired + "/checklist", RECRUITER).json()
                .get("items").get(0).get("item_id").asLong();
        assertEquals(200, api.post("/api/applications/" + hired + "/checklist/" + itemId + "/complete", null,
                RECRUITER).status());
        assertTrue(api.get("/api/applications/" + hired + "/checklist", RECRUITER).json()
                .get("items").get(0).get("completed").asBoolean());
    }

    @Test
    @DisplayName("9. Закрытие вакансии без кандидатуры started отклоняется")
    void earlyCloseIsRejected() {
        assertEquals(409, api.post("/api/vacancies/" + v1 + "/close", null, RECRUITER).status());
        confirmedApplication(v1, k1);
        ApiClient.Result result = api.post("/api/vacancies/" + v1 + "/close", null, RECRUITER);
        assertEquals(409, result.status());
        assertTrue(result.json().get("error").asText().contains("started"));
        assertEquals("open", vacancyStatus(v1));
        assertEquals(403, api.post("/api/vacancies/" + v1 + "/close", null, C1).status());
        assertEquals(404, api.post("/api/vacancies/999/close", null, RECRUITER).status());
    }

    @Test
    @DisplayName("10. Доступ другой компании и действия чужой роли")
    void accessControl() {
        assertEquals(403, api.get("/api/candidates/" + k1, C1).status());
        long applicationId = propose(v1, k1).id("application_id");
        assertEquals(200, api.get("/api/candidates/" + k1, C1).status());
        assertEquals(403, api.get("/api/candidates/" + k1, C2).status());
        assertEquals(403, api.get("/api/candidates/" + k2, C1).status());

        assertEquals(403, api.get("/api/vacancies/" + v1, C2).status());
        assertEquals(403, api.get("/api/vacancies/" + v1 + "/applications", C2).status());
        assertEquals(403, api.get("/api/applications/" + applicationId + "/history", C2).status());
        assertEquals(List.of(v2), idsOf(api.get("/api/vacancies", C2).json(), "vacancy_id"));
        assertEquals(List.of(v1, v2), idsOf(api.get("/api/vacancies", RECRUITER).json(), "vacancy_id"));

        assertEquals(403, api.post("/api/applications/" + applicationId + "/accept", null, C2).status());
        assertEquals(403, api.post("/api/applications/" + applicationId + "/reject", "{\"reason\":\"x\"}", C2)
                .status());
        assertEquals(403, api.post("/api/applications/" + applicationId + "/accept", null, RECRUITER).status());
        assertEquals("proposed", applicationStatus(applicationId));
        assertEquals(1, historyCount(applicationId));

        api.post("/api/applications/" + applicationId + "/accept", null, C1);
        assertEquals(403, api.post("/api/applications/" + applicationId + "/confirm-offer", null, RECRUITER)
                .status());
        assertEquals(403, api.post("/api/applications/" + applicationId + "/confirm-offer", null, C2).status());
        assertEquals("accepted", applicationStatus(applicationId));
        assertEquals(0, checklistCount(applicationId));

        api.post("/api/applications/" + applicationId + "/confirm-offer", null, C1);
        assertEquals(403, api.post("/api/applications/" + applicationId + "/start", null, C1).status());
        assertEquals("offer_confirmed", applicationStatus(applicationId));

        assertEquals(403, api.post("/api/applications",
                "{\"vacancy_id\":" + v1 + ",\"candidate_id\":" + k2 + "}", C1).status());
        assertEquals(403, api.post("/api/candidates", candidateJson("X", "Java", 1, "1"), C1).status());
        assertEquals(403, api.post("/api/vacancies", vacancyJson("X", "Java", 1, "1"), RECRUITER).status());
        assertEquals(3, scalar("SELECT COUNT(*) FROM candidate"));
        assertEquals(2, scalar("SELECT COUNT(*) FROM vacancy"));

        assertEquals(400, api.get("/api/vacancies").status());
        assertEquals(400, api.get("/api/vacancies", "X-Role", "admin").status());
        assertEquals(400, api.get("/api/vacancies", "X-Role", "company").status());
        assertEquals(400, api.get("/api/vacancies", "X-Role", "company", "X-Company-Id", "abc").status());
        assertEquals(403, api.get("/api/vacancies", "X-Role", "company", "X-Company-Id", "99").status());
    }

    @Test
    @DisplayName("11. Некорректные и повторные запросы")
    void invalidAndRepeatedRequests() {
        assertEquals(400, api.post("/api/vacancies", vacancyJson("Dev", "Java", -1, "1000"), C1).status());
        assertEquals(400, api.post("/api/vacancies", vacancyJson("Dev", "Java", 1, "0"), C1).status());
        assertEquals(400, api.post("/api/vacancies", vacancyJson("Dev", "Java", 1, "-5"), C1).status());
        assertEquals(400, api.post("/api/vacancies", vacancyJson("Dev", "", 1, "1000"), C1).status());
        assertEquals(400, api.post("/api/vacancies",
                "{\"title\":\"Dev\",\"specialization\":\"Java\",\"min_experience_years\":2.5,"
                        + "\"salary_budget_max\":1000}", C1).status());
        assertEquals(400, api.post("/api/vacancies",
                "{\"title\":\"Dev\",\"specialization\":\"Java\",\"min_experience_years\":\"3\","
                        + "\"salary_budget_max\":1000}", C1).status());
        assertEquals(400, api.post("/api/candidates", candidateJson("", "Java", 1, "1000"), RECRUITER).status());
        assertEquals(400, api.post("/api/candidates", candidateJson("Петр", "Java", -2, "1000"), RECRUITER)
                .status());
        assertEquals(400, api.post("/api/candidates", candidateJson("Петр", "Java", 2, "0"), RECRUITER).status());
        assertEquals(400, api.post("/api/candidates", "{\"name\":\"Петр\"", RECRUITER).status());
        assertEquals(400, api.post("/api/candidates", "[]", RECRUITER).status());
        assertEquals(400, api.post("/api/vacancies",
                "{\"title\":\"Dev\",\"specialization\":\"Java\",\"min_experience_years\":1,"
                        + "\"salary_budget_max\":1e-2147483648}", C1).status());
        assertEquals(400, api.post("/api/vacancies",
                "{\"title\":\"Dev\",\"specialization\":\"Java\",\"min_experience_years\":1,"
                        + "\"salary_budget_max\":1e99999999999}", C1).status());
        assertEquals(400, api.post("/api/vacancies", vacancyJson("\u00a0", "Java", 1, "1000"), C1).status());
        assertEquals(404, api.get("/api/unknown", RECRUITER).status());
        assertEquals(405, api.send("DELETE", "/api/vacancies/" + v1, null, RECRUITER).status());
        assertEquals(400, api.post("/api/candidates",
                "{\"name\":\"\",\"name\":\"Б\",\"specialization\":\"Java\",\"experience_years\":1,"
                        + "\"salary_expectation\":1000}", RECRUITER).status());
        assertEquals(400, api.post("/api/applications", "{\"vacancy_id\":\"1\"}", RECRUITER).status());
        assertEquals(400, api.get("/api/vacancies/abc", RECRUITER).status());
        assertEquals(2, scalar("SELECT COUNT(*) FROM vacancy"));
        assertEquals(3, scalar("SELECT COUNT(*) FROM candidate"));

        assertEquals(404, propose(999, k1).status());
        assertEquals(404, propose(v1, 999).status());
        assertEquals(404, api.get("/api/vacancies/999", RECRUITER).status());
        assertEquals(404, api.get("/api/candidates/999", RECRUITER).status());
        assertEquals(404, api.post("/api/applications/999/accept", null, C1).status());
        assertEquals(404, api.get("/api/applications/999/history", RECRUITER).status());

        assertEquals(201, propose(v1, k1).status());
        ApiClient.Result duplicate = propose(v1, k1);
        assertEquals(409, duplicate.status());
        assertTrue(duplicate.json().get("error").asText().contains("уже предлагался"));
        assertEquals(1, scalar("SELECT COUNT(*) FROM application WHERE vacancy_id = ? AND candidate_id = ?", v1, k1));
        assertEquals(201, propose(v2, k1).status());
        assertEquals(2, scalar("SELECT COUNT(*) FROM application"));
        assertEquals(2, scalar("SELECT COUNT(*) FROM application_history"));
    }

    @Test
    @DisplayName("11. Параллельные повторные запросы не создают дубликатов")
    void concurrentRepeatedRequests() throws Exception {
        List<Integer> proposeStatuses = parallel(10, () -> propose(v1, k1).status());
        assertEquals(1, proposeStatuses.stream().filter(s -> s == 201).count());
        assertEquals(9, proposeStatuses.stream().filter(s -> s == 409).count());
        assertEquals(1, scalar("SELECT COUNT(*) FROM application"));
        long applicationId = scalar("SELECT id FROM application");
        assertEquals(1, historyCount(applicationId));

        api.post("/api/applications/" + applicationId + "/accept", null, C1);
        List<Integer> confirmStatuses = parallel(10,
                () -> api.post("/api/applications/" + applicationId + "/confirm-offer", null, C1).status());
        assertEquals(1, confirmStatuses.stream().filter(s -> s == 200).count());
        assertEquals(9, confirmStatuses.stream().filter(s -> s == 409).count());
        assertEquals(4, checklistCount(applicationId));
        assertEquals(3, historyCount(applicationId));
    }

    @Test
    @DisplayName("12. Сводка по ролям и сохранность данных после перезапуска")
    void summaryAndRestart() throws IOException {
        long rejected = propose(v1, k2).id("application_id");
        api.post("/api/applications/" + rejected + "/reject", "{\"reason\":\"Мало опыта\"}", C1);
        long hired = confirmedApplication(v1, k1);
        api.post("/api/applications/" + hired + "/start", null, RECRUITER);
        long checklistItem = api.get("/api/applications/" + hired + "/checklist", RECRUITER).json()
                .get("items").get(2).get("item_id").asLong();
        api.post("/api/applications/" + hired + "/checklist/" + checklistItem + "/complete", null, RECRUITER);
        api.post("/api/vacancies/" + v1 + "/close", null, RECRUITER);
        long proposedV2 = propose(v2, k3).id("application_id");

        JsonNode recruiterSummary = api.get("/api/analytics/summary", RECRUITER).json();
        assertSummary(recruiterSummary, 1, 1, 1, 0, 1, 0, 1);
        assertSummary(api.get("/api/analytics/summary", C1).json(), 0, 1, 0, 0, 1, 0, 1);
        assertSummary(api.get("/api/analytics/summary", C2).json(), 1, 0, 1, 0, 0, 0, 0);
        assertEquals(scalar("SELECT COUNT(*) FROM application"),
                sum(recruiterSummary.get("applications")));
        assertEquals(scalar("SELECT COUNT(*) FROM vacancy"), sum(recruiterSummary.get("vacancies")));

        JsonNode historyBefore = api.get("/api/applications/" + hired + "/history", RECRUITER).json();
        JsonNode checklistBefore = api.get("/api/applications/" + hired + "/checklist", RECRUITER).json();

        app.close();
        startApp();

        assertEquals("closed", api.get("/api/vacancies/" + v1, RECRUITER).json().get("status").asText());
        assertEquals("Олег", api.get("/api/candidates/" + k3, RECRUITER).json().get("name").asText());
        assertEquals(historyBefore, api.get("/api/applications/" + hired + "/history", RECRUITER).json());
        assertEquals(checklistBefore, api.get("/api/applications/" + hired + "/checklist", RECRUITER).json());
        assertEquals("Мало опыта", api.get("/api/applications/" + rejected + "/history", C1).json()
                .get(1).get("reason").asText());
        assertEquals("proposed", api.get("/api/vacancies/" + v2 + "/applications", C2).json()
                .get(0).get("status").asText());
        assertEquals(proposedV2, api.get("/api/vacancies/" + v2 + "/applications", C2).json()
                .get(0).get("application_id").asLong());
        assertEquals(recruiterSummary, api.get("/api/analytics/summary", RECRUITER).json());
    }

    @Test
    @DisplayName("12. Подтверждённые изменения сохраняются после аварийной остановки базы")
    void committedDataSurvivesCrash() throws IOException, SQLException {
        long applicationId = confirmedApplication(v1, k1);
        try (Connection connection = DriverManager.getConnection(jdbcUrl, "sa", "");
             Statement statement = connection.createStatement()) {
            statement.execute("SHUTDOWN IMMEDIATELY");
        }
        app.close();
        startApp();

        assertEquals("offer_confirmed", applicationStatus(applicationId));
        assertEquals(3, historyCount(applicationId));
        assertEquals(4, checklistCount(applicationId));
        assertEquals(3, scalar("SELECT COUNT(*) FROM candidate"));
    }

    @Test
    @DisplayName("Доп. 1. Выгрузка кандидатур вакансии в CSV")
    void csvExport() {
        long first = propose(v1, k1).id("application_id");
        long second = propose(v1, k2).id("application_id");
        api.post("/api/applications/" + second + "/accept", null, C1);

        ApiClient.Result csv = api.get("/api/vacancies/" + v1 + "/applications/export", C1);
        assertEquals(200, csv.status());
        assertTrue(csv.contentType().startsWith("text/csv"));
        List<String> lines = csv.body().lines().toList();
        assertEquals("application_id,candidate_id,candidate_name,specialization,status", lines.get(0));
        assertEquals(first + "," + k1 + ",Иван,Java,proposed", lines.get(1));
        assertEquals(second + "," + k2 + ",Анна,Java,accepted", lines.get(2));
        assertEquals(3, lines.size());

        assertEquals(200, api.get("/api/vacancies/" + v1 + "/applications/export", RECRUITER).status());
        assertEquals(403, api.get("/api/vacancies/" + v1 + "/applications/export", C2).status());
        assertEquals(404, api.get("/api/vacancies/999/applications/export", RECRUITER).status());
    }

    @Test
    @DisplayName("Доп. 2. Количество предложенных кандидатур по каждой вакансии")
    void applicationsPerVacancy() {
        propose(v1, k1);
        propose(v1, k2);
        propose(v2, k3);

        JsonNode all = api.get("/api/analytics/vacancies", RECRUITER).json();
        assertEquals(2, all.size());
        assertEquals(v1, all.get(0).get("vacancy_id").asLong());
        assertEquals(scalar("SELECT COUNT(*) FROM application WHERE vacancy_id = ?", v1),
                all.get(0).get("applications_count").asLong());
        assertEquals(2, all.get(0).get("applications_count").asLong());
        assertEquals(1, all.get(1).get("applications_count").asLong());

        JsonNode own = api.get("/api/analytics/vacancies", C2).json();
        assertEquals(1, own.size());
        assertEquals(v2, own.get(0).get("vacancy_id").asLong());
    }

    private static List<Integer> parallel(int times, Callable<Integer> call) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(times);
        try {
            CountDownLatch ready = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < times; i++) {
                futures.add(pool.submit(() -> {
                    ready.await();
                    return call.call();
                }));
            }
            ready.countDown();
            List<Integer> result = new ArrayList<>();
            for (Future<Integer> future : futures) {
                result.add(future.get());
            }
            return result;
        } finally {
            pool.shutdownNow();
        }
    }

    private void startApp() throws IOException {
        app = App.start(jdbcUrl, 0);
        api = new ApiClient(app.port());
    }

    private ApiClient.Result propose(long vacancyId, long candidateId) {
        return api.post("/api/applications",
                "{\"vacancy_id\":" + vacancyId + ",\"candidate_id\":" + candidateId + "}", RECRUITER);
    }

    private long confirmedApplication(long vacancyId, long candidateId) {
        long applicationId = propose(vacancyId, candidateId).id("application_id");
        assertEquals(200, api.post("/api/applications/" + applicationId + "/accept", null, C1).status());
        assertEquals(200, api.post("/api/applications/" + applicationId + "/confirm-offer", null, C1).status());
        return applicationId;
    }

    private static String vacancyJson(String title, String specialization, int minExperience, String budget) {
        return "{\"title\":\"" + title + "\",\"specialization\":\"" + specialization
                + "\",\"min_experience_years\":" + minExperience + ",\"salary_budget_max\":" + budget + "}";
    }

    private static String candidateJson(String name, String specialization, int experience, String salary) {
        return "{\"name\":\"" + name + "\",\"specialization\":\"" + specialization
                + "\",\"experience_years\":" + experience + ",\"salary_expectation\":" + salary + "}";
    }

    private static List<Integer> scores(JsonNode report) {
        return idsOf(report.get("results"), "score").stream().map(Long::intValue).toList();
    }

    private static List<Long> idsOf(JsonNode array, String field) {
        return StreamSupport.stream(array.spliterator(), false)
                .map(node -> node.get(field).asLong())
                .toList();
    }

    private static long sum(JsonNode counts) {
        long total = 0;
        for (JsonNode value : counts) {
            total += value.asLong();
        }
        return total;
    }

    private static void assertSummary(JsonNode summary, long open, long closed, long proposed, long accepted,
                                      long rejected, long offerConfirmed, long started) {
        assertEquals(open, summary.get("vacancies").get("open").asLong());
        assertEquals(closed, summary.get("vacancies").get("closed").asLong());
        assertEquals(proposed, summary.get("applications").get("proposed").asLong());
        assertEquals(accepted, summary.get("applications").get("accepted").asLong());
        assertEquals(rejected, summary.get("applications").get("rejected").asLong());
        assertEquals(offerConfirmed, summary.get("applications").get("offer_confirmed").asLong());
        assertEquals(started, summary.get("applications").get("started").asLong());
    }

    private String applicationStatus(long applicationId) {
        return queryString("SELECT status FROM application WHERE id = ?", applicationId);
    }

    private String vacancyStatus(long vacancyId) {
        return queryString("SELECT status FROM vacancy WHERE id = ?", vacancyId);
    }

    private long historyCount(long applicationId) {
        return scalar("SELECT COUNT(*) FROM application_history WHERE application_id = ?", applicationId);
    }

    private long checklistCount(long applicationId) {
        return scalar("SELECT COUNT(*) FROM relocation_item WHERE application_id = ?", applicationId);
    }

    private long scalar(String sql, Object... params) {
        return Long.parseLong(queryString(sql, params));
    }

    private String queryString(String sql, Object... params) {
        try (Connection connection = DriverManager.getConnection(jdbcUrl, "sa", "");
             PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getString(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
