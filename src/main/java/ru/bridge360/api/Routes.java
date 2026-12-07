package ru.bridge360.api;

import ru.bridge360.domain.Caller;
import ru.bridge360.http.JsonBody;
import ru.bridge360.http.Request;
import ru.bridge360.http.Response;
import ru.bridge360.http.Router;
import ru.bridge360.service.AnalyticsService;
import ru.bridge360.service.ApplicationService;
import ru.bridge360.service.CandidateService;
import ru.bridge360.service.ChecklistService;
import ru.bridge360.service.MatchingService;
import ru.bridge360.service.VacancyService;

import java.math.BigDecimal;

public final class Routes {

    private final VacancyService vacancies;
    private final CandidateService candidates;
    private final MatchingService matching;
    private final ApplicationService applications;
    private final ChecklistService checklist;
    private final AnalyticsService analytics;

    public Routes(VacancyService vacancies, CandidateService candidates, MatchingService matching,
                  ApplicationService applications, ChecklistService checklist, AnalyticsService analytics) {
        this.vacancies = vacancies;
        this.candidates = candidates;
        this.matching = matching;
        this.applications = applications;
        this.checklist = checklist;
        this.analytics = analytics;
    }

    public Router router() {
        return new Router()
                .post("/api/vacancies", this::createVacancy)
                .get("/api/vacancies", r -> Response.ok(vacancies.list(r.caller())))
                .get("/api/vacancies/{id}", r -> Response.ok(vacancies.get(r.caller(), r.id("id"))))
                .get("/api/vacancies/{id}/applications",
                        r -> Response.ok(vacancies.applications(r.caller(), r.id("id"))))
                .get("/api/vacancies/{id}/applications/export", this::exportApplications)
                .get("/api/vacancies/{id}/matches", r -> Response.ok(matching.match(r.caller(), r.id("id"))))
                .post("/api/vacancies/{id}/close", r -> Response.ok(vacancies.close(r.caller(), r.id("id"))))
                .post("/api/candidates", this::createCandidate)
                .get("/api/candidates/{id}", r -> Response.ok(candidates.get(r.caller(), r.id("id"))))
                .post("/api/applications", this::propose)
                .post("/api/applications/{id}/accept",
                        r -> Response.ok(applications.accept(r.caller(), r.id("id"))))
                .post("/api/applications/{id}/reject", this::reject)
                .post("/api/applications/{id}/confirm-offer",
                        r -> Response.ok(applications.confirmOffer(r.caller(), r.id("id"))))
                .post("/api/applications/{id}/start",
                        r -> Response.ok(applications.start(r.caller(), r.id("id"))))
                .get("/api/applications/{id}/history",
                        r -> Response.ok(applications.history(r.caller(), r.id("id"))))
                .get("/api/applications/{id}/checklist",
                        r -> Response.ok(checklist.get(r.caller(), r.id("id"))))
                .post("/api/applications/{id}/checklist/{itemId}/complete",
                        r -> Response.ok(checklist.complete(r.caller(), r.id("id"), r.id("itemId"))))
                .get("/api/analytics/summary", r -> Response.ok(analytics.summary(r.caller())))
                .get("/api/analytics/vacancies", r -> Response.ok(analytics.applicationsPerVacancy(r.caller())));
    }

    private Response createVacancy(Request request) {
        Caller caller = request.caller();
        JsonBody body = request.json();
        String title = body.text("title");
        String specialization = body.text("specialization");
        Integer minExperience = body.nonNegativeInt("min_experience_years");
        BigDecimal budget = body.positiveAmount("salary_budget_max");
        body.validate();
        return Response.created(vacancies.create(caller, title, specialization, minExperience, budget));
    }

    private Response createCandidate(Request request) {
        Caller caller = request.caller();
        JsonBody body = request.json();
        String name = body.text("name");
        String specialization = body.text("specialization");
        Integer experience = body.nonNegativeInt("experience_years");
        BigDecimal expectation = body.positiveAmount("salary_expectation");
        body.validate();
        return Response.created(candidates.create(caller, name, specialization, experience, expectation));
    }

    private Response propose(Request request) {
        Caller caller = request.caller();
        JsonBody body = request.json();
        Long vacancyId = body.positiveId("vacancy_id");
        Long candidateId = body.positiveId("candidate_id");
        body.validate();
        return Response.created(applications.propose(caller, vacancyId, candidateId));
    }

    private Response reject(Request request) {
        Caller caller = request.caller();
        long applicationId = request.id("id");
        JsonBody body = request.optionalJson();
        String reason = body.optionalReason("reason");
        body.validate();
        return Response.ok(applications.reject(caller, applicationId, reason));
    }

    private Response exportApplications(Request request) {
        long vacancyId = request.id("id");
        String csv = vacancies.exportApplicationsCsv(request.caller(), vacancyId);
        return Response.csv(csv, "vacancy-" + vacancyId + "-applications.csv");
    }
}
