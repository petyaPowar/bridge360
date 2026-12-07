package ru.bridge360.repository;

import ru.bridge360.domain.Vacancy;
import ru.bridge360.domain.VacancyStatus;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class VacancyRepository {

    private static final String COLUMNS =
            "id, company_id, title, specialization, min_experience_years, salary_budget_max, status";

    public Vacancy insert(Connection connection, long companyId, String title, String specialization,
                          int minExperienceYears, BigDecimal salaryBudgetMax) throws SQLException {
        String sql = "INSERT INTO vacancy (company_id, title, specialization, min_experience_years, "
                + "salary_budget_max, status) VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, companyId);
            ps.setString(2, title);
            ps.setString(3, specialization);
            ps.setInt(4, minExperienceYears);
            ps.setBigDecimal(5, salaryBudgetMax);
            ps.setString(6, VacancyStatus.OPEN.code());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return findById(connection, keys.getLong(1)).orElseThrow();
            }
        }
    }

    public Optional<Vacancy> findById(Connection connection, long id) throws SQLException {
        return findOne(connection, "SELECT " + COLUMNS + " FROM vacancy WHERE id = ?", id);
    }

    public Optional<Vacancy> lockById(Connection connection, long id) throws SQLException {
        return findOne(connection, "SELECT " + COLUMNS + " FROM vacancy WHERE id = ? FOR UPDATE", id);
    }

    public List<Vacancy> findAll(Connection connection) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT " + COLUMNS + " FROM vacancy ORDER BY id")) {
            return readAll(ps);
        }
    }

    public List<Vacancy> findByCompany(Connection connection, long companyId) throws SQLException {
        String sql = "SELECT " + COLUMNS + " FROM vacancy WHERE company_id = ? ORDER BY id";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, companyId);
            return readAll(ps);
        }
    }

    public void updateStatus(Connection connection, long id, VacancyStatus status) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("UPDATE vacancy SET status = ? WHERE id = ?")) {
            ps.setString(1, status.code());
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    private Optional<Vacancy> findOne(Connection connection, String sql, long id) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            List<Vacancy> result = readAll(ps);
            return result.isEmpty() ? Optional.empty() : Optional.of(result.get(0));
        }
    }

    private static List<Vacancy> readAll(PreparedStatement ps) throws SQLException {
        List<Vacancy> result = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(new Vacancy(
                        rs.getLong("id"),
                        rs.getLong("company_id"),
                        rs.getString("title"),
                        rs.getString("specialization"),
                        rs.getInt("min_experience_years"),
                        Amounts.normalize(rs.getBigDecimal("salary_budget_max")),
                        VacancyStatus.fromCode(rs.getString("status"))));
            }
        }
        return result;
    }
}
