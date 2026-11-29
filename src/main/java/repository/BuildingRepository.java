package repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import model.AreaType;
import model.Building;

public class BuildingRepository {
    private final Database database;

    public BuildingRepository(Database database) {
        this.database = database;
    }

    public Building save(Building building) {
        return save(building, false);
    }

    public Building save(Building building, boolean isDemo) {
        String sql = "INSERT INTO buildings (name, area_type, notes, is_demo) VALUES (?, ?, ?, ?)";
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, building.getName());
            ps.setString(2, building.getAreaType().name());
            ps.setString(3, building.getNotes());
            ps.setInt(4, isDemo ? 1 : 0);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    building.setId(keys.getInt(1));
                }
            }
            return building;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to save building", e);
        }
    }

    public void update(Building building) {
        String sql = "UPDATE buildings SET name = ?, area_type = ?, notes = ? WHERE id = ?";
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, building.getName());
            ps.setString(2, building.getAreaType().name());
            ps.setString(3, building.getNotes());
            ps.setInt(4, building.getId());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update building id=" + building.getId(), e);
        }
    }

    public void delete(int id) {
        String sql = "DELETE FROM buildings WHERE id = ?";
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete building id=" + id, e);
        }
    }

    public List<Building> findAll() {
        String sql = "SELECT id, name, area_type, notes FROM buildings ORDER BY name ASC";
        List<Building> result = new ArrayList<>();
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                result.add(mapRow(rs));
            }
            return result;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to load buildings", e);
        }
    }

    public Optional<Building> findById(int id) {
        String sql = "SELECT id, name, area_type, notes FROM buildings WHERE id = ?";
        try (Connection conn = database.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find building id=" + id, e);
        }
    }

    private Building mapRow(ResultSet rs) throws SQLException {
        return new Building(
            rs.getInt("id"),
            rs.getString("name"),
            AreaType.valueOf(rs.getString("area_type")),
            rs.getString("notes")
        );
    }
}