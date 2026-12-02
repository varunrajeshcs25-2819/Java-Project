package repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import model.Meter;

public class MeterRepository {
    private final Database database;

    public MeterRepository(Database database) {
        this.database = database;
    }

    public Meter save(Meter meter) {
        return save(meter, false);
    }

    public Meter save(Meter meter, boolean isDemo) {
        String sql = "INSERT INTO meters (building_id, meter_code, unit, active, is_demo) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, meter.getBuildingId());
            ps.setString(2, meter.getMeterCode());
            ps.setString(3, meter.getUnit() != null ? meter.getUnit() : "litres");
            ps.setInt(4, meter.isActive() ? 1 : 0);
            ps.setInt(5, isDemo ? 1 : 0);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    meter.setId(keys.getInt(1));
                }
            }
            return meter;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to save meter", e);
        }
    }

    public void update(Meter meter) {
        String sql = "UPDATE meters SET building_id = ?, meter_code = ?, unit = ?, active = ? WHERE id = ?";
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, meter.getBuildingId());
            ps.setString(2, meter.getMeterCode());
            ps.setString(3, meter.getUnit() != null ? meter.getUnit() : "litres");
            ps.setInt(4, meter.isActive() ? 1 : 0);
            ps.setInt(5, meter.getId());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update meter id=" + meter.getId(), e);
        }
    }

    public void delete(int meterId) {
        String sql = "DELETE FROM meters WHERE id = ?";
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, meterId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete meter id=" + meterId, e);
        }
    }

    public List<Meter> findByBuilding(int buildingId) {
        String sql = "SELECT id, building_id, meter_code, unit, active FROM meters WHERE building_id = ? ORDER BY meter_code ASC";
        List<Meter> result = new ArrayList<>();
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, buildingId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
            }
            return result;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find meters for building id=" + buildingId, e);
        }
    }

    public List<Meter> findAll() {
        String sql = "SELECT id, building_id, meter_code, unit, active FROM meters ORDER BY meter_code ASC";
        List<Meter> result = new ArrayList<>();
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapRow(rs));
            }
            return result;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load meters", e);
        }
    }

    public java.util.Optional<Meter> findById(int id) {
        String sql = "SELECT id, building_id, meter_code, unit, active FROM meters WHERE id = ?";
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? java.util.Optional.of(mapRow(rs)) : java.util.Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find meter id=" + id, e);
        }
    }

    private Meter mapRow(ResultSet rs) throws SQLException {
        return new Meter(
            rs.getInt("id"),
            rs.getInt("building_id"),
            rs.getString("meter_code"),
            rs.getString("unit"),
            rs.getInt("active") == 1
        );
    }
}