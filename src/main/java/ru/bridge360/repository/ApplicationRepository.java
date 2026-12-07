package ru.bridge360.repository;

import ru.bridge360.domain.Application;
import ru.bridge360.domain.ApplicationStatus;
import ru.bridge360.domain.ApplicationWithCandidate;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class ApplicationRepository {

    private static final String UNIQUE_VIOLATION = "23505";

    public Optional<Application> insertIfAbsent(Connection connection, long vacancyId, long candidateId)
            throws SQLException {
        String sql = "INSERT INTO application (vacancy_id, candidate_id, status) VALUES (?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, vacancyId);
            ps.setLong(2, candidateId);
            ps.setString(3, ApplicationStatus.PROPOSED.code());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return Optional.of(new Application(keys.getLong(1), vacancyId, candidateId, ApplicationStatus.PROPOSED));
            }
        } catch (SQLException e) {
            if (UNIQUE_VIOLATION.equals(e.getSQLState())) {
                return Optional.empty();
            }
            throw e;
        }
    }

    public boolean existsPair(Connection connection, long vacancyId, long candidateId) throws SQLException {
        String sql = "SELECT 1 FROM application WHERE vacancy_id = ? AND candidate_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, vacancyId);
            ps.setLong(2, candidateId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public Optional<Application> findById(Connection connection, long id) throws SQLException {
        return findOne(connection, "SELECT id, vacancy_id, candidate_id, status FROM application WHERE id = ?", id);
    }

    public Optional<Application> lockById(Connection connection, long id) throws SQLException {
        return findOne(connection,
                "SELECT id, vacancy_id, candidate_id, status FROM application WHERE id = ? FOR UPDATE", id);
    }

    public void updateStatus(Connection connection, long id, ApplicationStatus status) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("UPDATE application SET status = ? WHERE id = ?")) {
            ps.setString(1, status.code());
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    public boolean hasStatus(Connection connection, long vacancyId, ApplicationStatus status) throws SQLException {
        String sql = "SELECT 1 FROM application WHERE vacancy_id = ? AND status = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, vacancyId);
            ps.setString(2, status.code());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public List<ApplicationWithCandidate> findByVacancy(Connection connection, long vacancyId) throws SQLException {
        String sql = "SELECT a.id AS a_id, a.vacancy_id AS a_vacancy_id, a.status AS a_status, "
                + "c.id AS c_id, c.name AS c_name, c.specialization AS c_specialization, "
                + "c.experience_years AS c_experience_years, c.salary_expectation AS c_salary_expectation "
                + "FROM application a JOIN candidate c ON c.id = a.candidate_id "
                + "WHERE a.vacancy_id = ? ORDER BY a.id";
        List<ApplicationWithCandidate> result = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, vacancyId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(new ApplicationWithCandidate(
                            rs.getLong("a_id"),
                            rs.getLong("a_vacancy_id"),
                            ApplicationStatus.fromCode(rs.getString("a_status")),
                            CandidateRepository.map(rs, "c_")));
                }
            }
        }
        return result;
    }

    private Optional<Application> findOne(Connection connection, String sql, long id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(new Application(
                        rs.getLong("id"),
                        rs.getLong("vacancy_id"),
                        rs.getLong("candidate_id"),
                        ApplicationStatus.fromCode(rs.getString("status"))));
            }
        }
    }
}
