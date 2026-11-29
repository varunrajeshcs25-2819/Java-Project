package repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import model.AuditEntry;

public class AuditRepository {
    private final Database database;

    public AuditRepository(Database database) {
        this.database = database;
    }

    public List<AuditEntry> findAll() {
        String sql = """
            SELECT id, reading_id, action, old_value, new_value, changed_at
            FROM audit_log
            ORDER BY id DESC
            """;
        List<AuditEntry> result = new ArrayList<>();
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapRow(rs));
            }
            return result;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load audit log entries", e);
        }
    }

    private AuditEntry mapRow(ResultSet rs) throws SQLException {
        double oldVal = rs.getDouble("old_value");
        Double oldValue = rs.wasNull() ? null : oldVal;

        double newVal = rs.getDouble("new_value");
        Double newValue = rs.wasNull() ? null : newVal;

        return new AuditEntry(
            rs.getInt("id"),
            rs.getInt("reading_id"),
            rs.getString("action"),
            oldValue,
            newValue,
            LocalDateTime.parse(rs.getString("changed_at"))
        );
    }
}