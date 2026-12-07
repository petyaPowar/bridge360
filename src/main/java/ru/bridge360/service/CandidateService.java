package ru.bridge360.service;

import ru.bridge360.db.Database;
import ru.bridge360.domain.Caller;
import ru.bridge360.domain.Candidate;
import ru.bridge360.domain.Role;
import ru.bridge360.http.ApiException;
import ru.bridge360.repository.CandidateRepository;

import java.math.BigDecimal;

public final class CandidateService {

    private final Database db;
    private final CandidateRepository candidates;

    public CandidateService(Database db, CandidateRepository candidates) {
        this.db = db;
        this.candidates = candidates;
    }

    public Candidate create(Caller caller, String name, String specialization, int experienceYears,
                            BigDecimal salaryExpectation) {
        Access.requireRole(caller, Role.RECRUITER);
        return db.inTransaction(connection -> candidates.insert(connection, name, specialization, experienceYears,
                salaryExpectation));
    }

    public Candidate get(Caller caller, long candidateId) {
        return db.inTransaction(connection -> {
            Candidate candidate = candidates.findById(connection, candidateId)
                    .orElseThrow(() -> ApiException.notFound("Кандидат " + candidateId + " не найден"));
            if (caller.isCompany() && !candidates.isProposedToCompany(connection, candidateId, caller.companyId())) {
                throw ApiException.forbidden("Кандидат " + candidateId
                        + " не предлагался на вакансии компании " + caller.companyId());
            }
            return candidate;
        });
    }
}
