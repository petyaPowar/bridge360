package ru.bridge360;

import org.junit.jupiter.api.Test;
import ru.bridge360.domain.Candidate;
import ru.bridge360.domain.Vacancy;
import ru.bridge360.domain.VacancyStatus;
import ru.bridge360.service.Matching;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MatchingTest {

    private static final Vacancy V1 = vacancy(1, "Java", 3, 200000);
    private static final Vacancy V2 = vacancy(2, "QA", 2, 150000);
    private static final Candidate K1 = candidate(1, "Иван", "Java", 4, 180000);
    private static final Candidate K2 = candidate(2, "Анна", "Java", 1, 190000);
    private static final Candidate K3 = candidate(3, "Олег", "QA", 1, 230000);

    @Test
    void ranksTrainingSetForV1() {
        List<Matching.MatchResult> results = Matching.rank(V1, List.of(K3, K2, K1));
        assertEquals(List.of(1L, 2L, 3L), results.stream().map(Matching.MatchResult::candidateId).toList());
        assertEquals(List.of(3, 2, 0), results.stream().map(Matching.MatchResult::score).toList());
    }

    @Test
    void ranksTrainingSetForV2WithTieBrokenByCandidateId() {
        List<Matching.MatchResult> results = Matching.rank(V2, List.of(K3, K2, K1));
        assertEquals(List.of(1L, 3L, 2L), results.stream().map(Matching.MatchResult::candidateId).toList());
        assertEquals(List.of(1, 1, 0), results.stream().map(Matching.MatchResult::score).toList());
    }

    @Test
    void explainsEveryCriterion() {
        Matching.MatchResult k2 = Matching.evaluate(V1, K2);
        assertEquals(List.of("specialization", "experience", "salary"),
                k2.criteria().stream().map(Matching.CriterionResult::criterion).toList());
        assertTrue(k2.criteria().get(0).matched());
        assertFalse(k2.criteria().get(1).matched());
        assertEquals(0, k2.criteria().get(1).points());
        assertTrue(k2.criteria().get(1).explanation().contains("опыта недостаточно"));
        assertTrue(k2.criteria().get(2).matched());
    }

    @Test
    void comparesSpecializationIgnoringCaseAndOuterSpaces() {
        Candidate candidate = candidate(10, "Тест", "  jAvA ", 3, 200000);
        Matching.MatchResult result = Matching.evaluate(V1, candidate);
        assertTrue(result.criteria().get(0).matched());
        assertEquals(3, result.score());
    }

    @Test
    void boundaryValuesCountAsMatch() {
        Candidate exact = candidate(11, "Граница", "Java", 3, 200000);
        assertEquals(3, Matching.evaluate(V1, exact).score());
        Candidate over = candidate(12, "Сверх", "Java", 2, 200000.01);
        Matching.MatchResult result = Matching.evaluate(V1, over);
        assertEquals(1, result.score());
        assertFalse(result.criteria().get(2).matched());
    }

    private static Vacancy vacancy(long id, String specialization, int minExperience, double budget) {
        return new Vacancy(id, 1, "Вакансия", specialization, minExperience, BigDecimal.valueOf(budget),
                VacancyStatus.OPEN);
    }

    private static Candidate candidate(long id, String name, String specialization, int experience, double salary) {
        return new Candidate(id, name, specialization, experience, BigDecimal.valueOf(salary));
    }
}
