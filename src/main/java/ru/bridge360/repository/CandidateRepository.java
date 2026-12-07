package ru.bridge360.repository;

import ru.bridge360.domain.Candidate;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class CandidateRepository {

    private static final String COLUMNS = "id, name, specialization, experience_years, salary_expectation";

    public Candidate insert(Connection connection, String name, String specialization, int experienceYears,
                            BigDecimal salaryExpectation) throws SQLException {
        String sql = "INSERT INTO candidate (name, specialization, experience_years, salary_expectation) "
                + "VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, specialization);
            ps.setInt(3, experienceYears);
            ps.setBigDecimal(4, salaryExpectation);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return findById(connection, keys.getLong(1)).orElseThrow();
            }
        }
    }

    public Optional<Candidate> findById(Connection connection, long id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT " + COLUMNS + " FROM candidate WHERE id = ?")) {
            ps.setLong(1, id);
            List<Candidate> result = readAll(ps);
            return result.isEmpty() ? Optional.empty() : Optional.of(result.get(0));
        }
    }

    public List<Candidate> findAll(Connection connection) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT " + COLUMNS + " FROM candidate ORDER BY id")) {
            return readAll(ps);
        }
    }

    public boolean isProposedToCompany(Connection connection, long candidateId, long companyId) throws SQLException {
        String sql = "SELECT 1 FROM application a JOIN vacancy v ON v.id = a.vacancy_id "
                + "WHERE a.candidate_id = ? AND v.company_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, candidateId);
            ps.setLong(2, companyId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    static Candidate map(ResultSet rs, String prefix) throws SQLException {
        return new Candidate(
                rs.getLong(prefix + "id"),
                rs.getString(prefix + "name"),
                rs.getString(prefix + "specialization"),
                rs.getInt(prefix + "experience_years"),
                Amounts.normalize(rs.getBigDecimal(prefix + "salary_expectation")));
    }

    private static List<Candidate> readAll(PreparedStatement ps) throws SQLException {
        List<Candidate> result = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(map(rs, ""));
            }
        }
        return result;
    }
}
