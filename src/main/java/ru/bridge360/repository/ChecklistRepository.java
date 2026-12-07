package ru.bridge360.repository;

import ru.bridge360.domain.ChecklistItem;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class ChecklistRepository {

    public void insertItems(Connection connection, long applicationId, List<String> itemNames) throws SQLException {
        String sql = "INSERT INTO relocation_item (application_id, position, item_name, completed) VALUES (?, ?, ?, FALSE)";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (int i = 0; i < itemNames.size(); i++) {
                ps.setLong(1, applicationId);
                ps.setInt(2, i + 1);
                ps.setString(3, itemNames.get(i));
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    public List<ChecklistItem> findByApplication(Connection connection, long applicationId) throws SQLException {
        String sql = "SELECT id, application_id, item_name, completed FROM relocation_item "
                + "WHERE application_id = ? ORDER BY position";
        List<ChecklistItem> result = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, applicationId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(map(rs));
                }
            }
        }
        return result;
    }

    public Optional<ChecklistItem> findItem(Connection connection, long applicationId, long itemId) throws SQLException {
        String sql = "SELECT id, application_id, item_name, completed FROM relocation_item "
                + "WHERE id = ? AND application_id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, itemId);
            ps.setLong(2, applicationId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public void markCompleted(Connection connection, long itemId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("UPDATE relocation_item SET completed = TRUE WHERE id = ?")) {
            ps.setLong(1, itemId);
            ps.executeUpdate();
        }
    }

    private static ChecklistItem map(ResultSet rs) throws SQLException {
        return new ChecklistItem(rs.getLong("id"), rs.getLong("application_id"), rs.getString("item_name"),
                rs.getBoolean("completed"));
    }
}
