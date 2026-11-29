package repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import model.Alert;

public class AlertRepository {
    private final Database database;

    public AlertRepository(Database database) {
        this.database = database;
    }

    public Alert save(Alert alert) {
        return save(alert, false);
    }

    public Alert save(Alert alert, boolean isDemo) {
        String sql = """
            INSERT INTO alerts (meter_id, building_id, alert_date, actual_use, baseline_use, percent_increase, status, is_demo)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?)
            """;
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, alert.getMeterId());
            ps.setInt(2, alert.getBuildingId());
            ps.setString(3, alert.getDate().toString());
            ps.setDouble(4, alert.getActualUse());
            ps.setDouble(5, alert.getBaselineUse());
            ps.setDouble(6, alert.getPercentIncrease());
            ps.setString(7, alert.getStatus());
            ps.setInt(8, isDemo ? 1 : 0);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    alert.setId(keys.getInt(1));
                }
            }
            return alert;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to save alert", e);
        }
    }

    public List<Alert> findAll() {
        String sql = """
            SELECT id, meter_id, building_id, alert_date, actual_use, baseline_use, percent_increase, status
            FROM alerts
            ORDER BY alert_date DESC, id DESC
            """;
        List<Alert> result = new ArrayList<>();
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapRow(rs));
            }
            return result;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load alerts", e);
        }
    }

    public List<Alert> findByDateRange(LocalDate from, LocalDate to) {
        String sql = """
            SELECT id, meter_id, building_id, alert_date, actual_use, baseline_use, percent_increase, status
            FROM alerts
            WHERE alert_date BETWEEN ? AND ?
            ORDER BY alert_date DESC, id DESC
            """;
        List<Alert> result = new ArrayList<>();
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
            throw new IllegalStateException("Failed to find alerts in range " + from + " to " + to, e);
        }
    }

    private Alert mapRow(ResultSet rs) throws SQLException {
        return new Alert(
            rs.getInt("id"),
            rs.getInt("meter_id"),
            rs.getInt("building_id"),
            LocalDate.parse(rs.getString("alert_date")),
            rs.getDouble("actual_use"),
            rs.getDouble("baseline_use"),
            rs.getDouble("percent_increase"),
            rs.getString("status")
        );
    }
}