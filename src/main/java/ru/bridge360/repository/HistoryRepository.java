package ru.bridge360.repository;

import ru.bridge360.domain.ApplicationStatus;
import ru.bridge360.domain.HistoryEntry;
import ru.bridge360.domain.Role;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

public final class HistoryRepository {

    public void insert(Connection connection, long applicationId, ApplicationStatus from, ApplicationStatus to,
                       Role actor, String reason, OffsetDateTime changedAt) throws SQLException {
        String sql = "INSERT INTO application_history (application_id, from_status, to_status, actor_role, reason, "
                + "changed_at) VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, applicationId);
            ps.setString(2, from == null ? null : from.code());
            ps.setString(3, to.code());
            ps.setString(4, actor.code());
            ps.setString(5, reason);
            ps.setObject(6, changedAt);
            ps.executeUpdate();
        }
    }

    public List<HistoryEntry> findByApplication(Connection connection, long applicationId) throws SQLException {
        String sql = "SELECT from_status, to_status, actor_role, reason, changed_at FROM application_history "
                + "WHERE application_id = ? ORDER BY id";
        List<HistoryEntry> result = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, applicationId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String from = rs.getString("from_status");
                    result.add(new HistoryEntry(
                            from == null ? null : ApplicationStatus.fromCode(from),
                            ApplicationStatus.fromCode(rs.getString("to_status")),
                            rs.getString("actor_role"),
                            rs.getString("reason"),
                            rs.getObject("changed_at", OffsetDateTime.class).toString()));
                }
            }
        }
        return result;
    }
}
