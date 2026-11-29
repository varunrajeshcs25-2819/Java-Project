package repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import model.Reading;

public class ReadingRepository {
    private final Database database;

    public ReadingRepository(Database database) {
        this.database = database;
    }

    public Reading save(Reading reading) {
        return save(reading, false);
    }

    public Reading save(Reading reading, boolean isDemo) {
        String insertReadingSql = """
            INSERT INTO readings (meter_id, reading_date, value, recorded_at, note, is_demo)
            VALUES (?, ?, ?, ?, ?, ?)
            """;
        String insertAuditSql = """
            INSERT INTO audit_log (reading_id, action, old_value, new_value, changed_at, is_demo)
            VALUES (?, 'ADDED', NULL, ?, ?, ?)
            """;

        LocalDateTime recordedAt = reading.getRecordedAt() != null ? reading.getRecordedAt() : LocalDateTime.now();
        reading.setRecordedAt(recordedAt);

        try (Connection conn = database.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int generatedId;
                try (PreparedStatement ps = conn.prepareStatement(insertReadingSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, reading.getMeterId());
                    ps.setString(2, reading.getReadingDate().toString());
                    ps.setDouble(3, reading.getValue());
                    ps.setString(4, recordedAt.toString());
                    ps.setString(5, reading.getNote());
                    ps.setInt(6, isDemo ? 1 : 0);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            throw new SQLException("No generated ID returned for reading");
                        }
                        generatedId = keys.getInt(1);
                        reading.setId(generatedId);
                    }
                }

                try (PreparedStatement auditPs = conn.prepareStatement(insertAuditSql)) {
                    auditPs.setInt(1, generatedId);
                    auditPs.setDouble(2, reading.getValue());
                    auditPs.setString(3, LocalDateTime.now().toString());
                    auditPs.setInt(4, isDemo ? 1 : 0);
                    auditPs.executeUpdate();
                }

                conn.commit();
                return reading;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to save reading with audit entry", e);
        }
    }

    public void update(Reading reading) {
        update(reading, false);
    }

    public void update(Reading reading, boolean isDemo) {
        String selectOldSql = "SELECT value FROM readings WHERE id = ?";
        String updateReadingSql = "UPDATE readings SET meter_id = ?, reading_date = ?, value = ?, note = ? WHERE id = ?";
        String insertAuditSql = """
            INSERT INTO audit_log (reading_id, action, old_value, new_value, changed_at, is_demo)
            VALUES (?, 'EDITED', ?, ?, ?, ?)
            """;

        try (Connection conn = database.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Double oldValue = null;
                try (PreparedStatement selectPs = conn.prepareStatement(selectOldSql)) {
                    selectPs.setInt(1, reading.getId());
                    try (ResultSet rs = selectPs.executeQuery()) {
                        if (rs.next()) {
                            oldValue = rs.getDouble("value");
                        }
                    }
                }

                try (PreparedStatement updatePs = conn.prepareStatement(updateReadingSql)) {
                    updatePs.setInt(1, reading.getMeterId());
                    updatePs.setString(2, reading.getReadingDate().toString());
                    updatePs.setDouble(3, reading.getValue());
                    updatePs.setString(4, reading.getNote());
                    updatePs.setInt(5, reading.getId());
                    updatePs.executeUpdate();
                }

                try (PreparedStatement auditPs = conn.prepareStatement(insertAuditSql)) {
                    auditPs.setInt(1, reading.getId());
                    if (oldValue != null) {
                        auditPs.setDouble(2, oldValue);
                    } else {
                        auditPs.setNull(2, Types.REAL);
                    }
                    auditPs.setDouble(3, reading.getValue());
                    auditPs.setString(4, LocalDateTime.now().toString());
                    auditPs.setInt(5, isDemo ? 1 : 0);
                    auditPs.executeUpdate();
                }

                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update reading id=" + reading.getId() + " with audit entry", e);
        }
    }

    public void delete(int readingId) {
        String selectOldSql = "SELECT value FROM readings WHERE id = ?";
        String deleteSql = "DELETE FROM readings WHERE id = ?";
        String insertAuditSql = """
            INSERT INTO audit_log (reading_id, action, old_value, new_value, changed_at, is_demo)
            VALUES (?, 'DELETED', ?, NULL, ?, 0)
            """;

        try (Connection conn = database.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Double oldValue = null;
                try (PreparedStatement selectPs = conn.prepareStatement(selectOldSql)) {
                    selectPs.setInt(1, readingId);
                    try (ResultSet rs = selectPs.executeQuery()) {
                        if (rs.next()) {
                            oldValue = rs.getDouble("value");
                        }
                    }
                }

                try (PreparedStatement delPs = conn.prepareStatement(deleteSql)) {
                    delPs.setInt(1, readingId);
                    delPs.executeUpdate();
                }

                try (PreparedStatement auditPs = conn.prepareStatement(insertAuditSql)) {
                    auditPs.setInt(1, readingId);
                    if (oldValue != null) {
                        auditPs.setDouble(2, oldValue);
                    } else {
                        auditPs.setNull(2, Types.REAL);
                    }
                    auditPs.setString(3, LocalDateTime.now().toString());
                    auditPs.executeUpdate();
                }

                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete reading id=" + readingId, e);
        }
    }

    public List<Reading> findByMeter(int meterId) {
        String sql = """
            SELECT id, meter_id, reading_date, value, recorded_at, note
            FROM readings
            WHERE meter_id = ?
            ORDER BY reading_date ASC
            """;
        List<Reading> result = new ArrayList<>();
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, meterId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
            return result;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find readings for meter id=" + meterId, e);
        }
    }

    public List<Reading> findByDateRange(LocalDate from, LocalDate to) {
        String sql = """
            SELECT id, meter_id, reading_date, value, recorded_at, note
            FROM readings
            WHERE reading_date BETWEEN ? AND ?
            ORDER BY reading_date ASC, meter_id ASC
            """;
        List<Reading> result = new ArrayList<>();
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, from.toString());
            ps.setString(2, to.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
            return result;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find readings in range " + from + " to " + to, e);
        }
    }

    public Optional<Reading> findLatestBefore(int meterId, LocalDate date) {
        String sql = """
            SELECT id, meter_id, reading_date, value, recorded_at, note
            FROM readings
            WHERE meter_id = ? AND reading_date < ?
            ORDER BY reading_date DESC
            LIMIT 1
            """;
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, meterId);
            ps.setString(2, date.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find latest reading before " + date + " for meter " + meterId, e);
        }
    }

    private Reading mapRow(ResultSet rs) throws SQLException {
        String recordedStr = rs.getString("recorded_at");
        LocalDateTime recordedAt = recordedStr != null ? LocalDateTime.parse(recordedStr) : LocalDateTime.now();
        return new Reading(
            rs.getInt("id"),
            rs.getInt("meter_id"),
            LocalDate.parse(rs.getString("reading_date")),
            rs.getDouble("value"),
            recordedAt,
            rs.getString("note")
        );
    }
}