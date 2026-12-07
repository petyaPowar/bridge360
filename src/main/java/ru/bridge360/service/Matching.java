package ru.bridge360.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import ru.bridge360.domain.Candidate;
import ru.bridge360.domain.Vacancy;

import java.util.Comparator;
import java.util.List;

public final class Matching {

    private Matching() {
    }

    public static List<MatchResult> rank(Vacancy vacancy, List<Candidate> candidates) {
        return candidates.stream()
                .map(candidate -> evaluate(vacancy, candidate))
                .sorted(Comparator.comparingInt(MatchResult::score).reversed()
                        .thenComparingLong(MatchResult::candidateId))
                .toList();
    }

    public static MatchResult evaluate(Vacancy vacancy, Candidate candidate) {
        List<CriterionResult> criteria = List.of(
                specialization(vacancy, candidate),
                experience(vacancy, candidate),
                salary(vacancy, candidate));
        int score = criteria.stream().mapToInt(CriterionResult::points).sum();
        return new MatchResult(candidate.id(), candidate.name(), score, criteria);
    }

    private static CriterionResult specialization(Vacancy vacancy, Candidate candidate) {
        boolean matched = candidate.specialization().strip().equalsIgnoreCase(vacancy.specialization().strip());
        String explanation = matched
                ? "Специализация кандидата «" + candidate.specialization() + "» совпадает со специализацией вакансии «"
                        + vacancy.specialization() + "»"
                : "Специализация кандидата «" + candidate.specialization()
                        + "» не совпадает со специализацией вакансии «" + vacancy.specialization() + "»";
        return CriterionResult.of("specialization", matched, explanation);
    }

    private static CriterionResult experience(Vacancy vacancy, Candidate candidate) {
        boolean matched = candidate.experienceYears() >= vacancy.minExperienceYears();
        String explanation = "Опыт кандидата " + candidate.experienceYears() + " (лет), требуется не меньше "
                + vacancy.minExperienceYears() + (matched ? ": условие выполнено" : ": опыта недостаточно");
        return CriterionResult.of("experience", matched, explanation);
    }

    private static CriterionResult salary(Vacancy vacancy, Candidate candidate) {
        boolean matched = candidate.salaryExpectation().compareTo(vacancy.salaryBudgetMax()) <= 0;
        String explanation = "Зарплатные ожидания кандидата " + candidate.salaryExpectation().toPlainString()
                + (matched ? " не превышают" : " превышают") + " бюджет вакансии "
                + vacancy.salaryBudgetMax().toPlainString();
        return CriterionResult.of("salary", matched, explanation);
    }

    public record CriterionResult(
            @JsonProperty("criterion") String criterion,
            @JsonProperty("matched") boolean matched,
            @JsonProperty("points") int points,
            @JsonProperty("explanation") String explanation) {

        static CriterionResult of(String criterion, boolean matched, String explanation) {
            return new CriterionResult(criterion, matched, matched ? 1 : 0, explanation);
        }
    }

    public record MatchResult(
            @JsonProperty("candidate_id") long candidateId,
            @JsonProperty("name") String name,
            @JsonProperty("score") int score,
            @JsonProperty("criteria") List<CriterionResult> criteria) {
    }
}
