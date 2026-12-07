package ru.bridge360.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AnalyticsRepository {

    public Map<String, Long> vacancyStatusCounts(Connection connection, Long companyId) throws SQLException {
        String sql = "SELECT status, COUNT(*) AS cnt FROM vacancy"
                + (companyId == null ? "" : " WHERE company_id = ?")
                + " GROUP BY status";
        return counts(connection, sql, companyId);
    }

    public Map<String, Long> applicationStatusCounts(Connection connection, Long companyId) throws SQLException {
        String sql = "SELECT a.status AS status, COUNT(*) AS cnt FROM application a "
                + "JOIN vacancy v ON v.id = a.vacancy_id"
                + (companyId == null ? "" : " WHERE v.company_id = ?")
                + " GROUP BY a.status";
        return counts(connection, sql, companyId);
    }

    public List<VacancyApplicationCount> applicationsPerVacancy(Connection connection, Long companyId)
            throws SQLException {
        String sql = "SELECT v.id AS vacancy_id, v.company_id AS company_id, v.title AS title, v.status AS status, "
                + "COUNT(a.id) AS cnt FROM vacancy v LEFT JOIN application a ON a.vacancy_id = v.id"
                + (companyId == null ? "" : " WHERE v.company_id = ?")
                + " GROUP BY v.id, v.company_id, v.title, v.status ORDER BY v.id";
        List<VacancyApplicationCount> result = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            if (companyId != null) {
                ps.setLong(1, companyId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(new VacancyApplicationCount(rs.getLong("vacancy_id"), rs.getLong("company_id"),
                            rs.getString("title"), rs.getString("status"), rs.getLong("cnt")));
                }
            }
        }
        return result;
    }

    private static Map<String, Long> counts(Connection connection, String sql, Long companyId) throws SQLException {
        Map<String, Long> result = new LinkedHashMap<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            if (companyId != null) {
                ps.setLong(1, companyId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.put(rs.getString("status"), rs.getLong("cnt"));
                }
            }
        }
        return result;
    }

    public record VacancyApplicationCount(long vacancyId, long companyId, String title, String status, long count) {
    }
}
