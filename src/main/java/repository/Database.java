package repository;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

public class Database {
    private static final String DEFAULT_DB_PATH = "water_audit.db";
    private final Path dbPath;
    private final String jdbcUrl;

    public Database() {
        this(DEFAULT_DB_PATH);
    }

    public Database(String dbFilePath) {
        this.dbPath = Path.of(dbFilePath).toAbsolutePath();
        if (this.dbPath.getParent() != null) {
            try {
                Files.createDirectories(this.dbPath.getParent());
            } catch (Exception e) {
                throw new IllegalStateException("Failed to create database directory", e);
            }
        }
        this.jdbcUrl = "jdbc:sqlite:" + this.dbPath;
        initializeSchema();
    }

    public Path getDbPath() {
        return dbPath;
    }

    public Connection getConnection() throws SQLException {
        Connection conn = DriverManager.getConnection(jdbcUrl);
        try (Statement stmt = conn.createStatement()) {
            stmt.execute("PRAGMA foreign_keys = ON;");
        }
        return conn;
    }

    public final void initializeSchema() {
        String sql = """
            CREATE TABLE IF NOT EXISTS buildings (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                area_type TEXT NOT NULL CHECK (area_type IN ('HOSTEL', 'LAB', 'CANTEEN', 'DEPARTMENT')),
                notes TEXT,
                is_demo INTEGER NOT NULL DEFAULT 0 CHECK (is_demo IN (0, 1))
            );

            CREATE TABLE IF NOT EXISTS meters (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                building_id INTEGER NOT NULL,
                meter_code TEXT NOT NULL UNIQUE,
                unit TEXT NOT NULL DEFAULT 'litres',
                active INTEGER NOT NULL DEFAULT 1 CHECK (active IN (0, 1)),
                is_demo INTEGER NOT NULL DEFAULT 0 CHECK (is_demo IN (0, 1)),
                FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS readings (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                meter_id INTEGER NOT NULL,
                reading_date TEXT NOT NULL,
                value REAL NOT NULL CHECK (value >= 0),
                recorded_at TEXT NOT NULL,
                note TEXT,
                is_demo INTEGER NOT NULL DEFAULT 0 CHECK (is_demo IN (0, 1)),
                FOREIGN KEY (meter_id) REFERENCES meters(id) ON DELETE CASCADE,
                UNIQUE (meter_id, reading_date)
            );

            CREATE TABLE IF NOT EXISTS alerts (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                meter_id INTEGER NOT NULL,
                building_id INTEGER NOT NULL,
                alert_date TEXT NOT NULL,
                actual_use REAL NOT NULL CHECK (actual_use >= 0),
                baseline_use REAL NOT NULL CHECK (baseline_use >= 0),
                percent_increase REAL NOT NULL,
                status TEXT NOT NULL,
                is_demo INTEGER NOT NULL DEFAULT 0 CHECK (is_demo IN (0, 1)),
                FOREIGN KEY (meter_id) REFERENCES meters(id) ON DELETE CASCADE,
                FOREIGN KEY (building_id) REFERENCES buildings(id) ON DELETE CASCADE
            );

            CREATE TABLE IF NOT EXISTS audit_log (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                reading_id INTEGER,
                action TEXT NOT NULL CHECK (action IN ('ADDED', 'EDITED', 'DELETED')),
                old_value REAL,
                new_value REAL,
                changed_at TEXT NOT NULL,
                is_demo INTEGER NOT NULL DEFAULT 0 CHECK (is_demo IN (0, 1))
            );

            CREATE TABLE IF NOT EXISTS settings (
                setting_key TEXT PRIMARY KEY,
                setting_value TEXT NOT NULL
            );

            INSERT OR IGNORE INTO settings (setting_key, setting_value)
            VALUES ('anomaly_threshold_percent', '30.0');

            INSERT OR IGNORE INTO settings (setting_key, setting_value)
            VALUES ('anomaly_baseline_days', '7');
            """;

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.executeUpdate(sql);
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to initialize database schema", e);
        }
    }

    public String getSetting(String key, String defaultValue) {
        String sql = "SELECT setting_value FROM settings WHERE setting_key = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("setting_value") : defaultValue;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to read setting: " + key, e);
        }
    }

    public void setSetting(String key, String value) {
        String sql = """
            INSERT INTO settings (setting_key, setting_value)
            VALUES (?, ?)
            ON CONFLICT(setting_key) DO UPDATE SET setting_value = excluded.setting_value
            """;
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            ps.setString(2, value);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to write setting: " + key, e);
        }
    }

    public double getAnomalyThresholdPercent() {
        return Double.parseDouble(getSetting("anomaly_threshold_percent", "30.0"));
    }

    public void setAnomalyThresholdPercent(double thresholdPercent) {
        setSetting("anomaly_threshold_percent", Double.toString(thresholdPercent));
    }

    public int getAnomalyBaselineDays() {
        return Integer.parseInt(getSetting("anomaly_baseline_days", "7"));
    }

    public void setAnomalyBaselineDays(int baselineDays) {
        setSetting("anomaly_baseline_days", Integer.toString(baselineDays));
    }

    public boolean hasDemoData() {
        String sql = "SELECT EXISTS(SELECT 1 FROM buildings WHERE is_demo = 1) "
            + "OR EXISTS(SELECT 1 FROM readings WHERE is_demo = 1)";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() && rs.getInt(1) == 1;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to check demo data status", e);
        }
    }

    public void backupDatabase(Path targetPath) {
        try {
            Path resolved = targetPath.toAbsolutePath();
            if (resolved.equals(dbPath)) {
                throw new IllegalArgumentException("Backup destination must be different from the active database file.");
            }
            if (resolved.getParent() != null) {
                Files.createDirectories(resolved.getParent());
            }
            Files.deleteIfExists(resolved);
            String escapedPath = resolved.toString().replace("'", "''");
            String sql = "VACUUM INTO '" + escapedPath + "';";
            try (Connection conn = getConnection();
                 Statement stmt = conn.createStatement()) {
                stmt.execute(sql);
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to back up database to " + targetPath, e);
        }
    }

    public void restoreDatabase(Path sourcePath) {
        try {
            Path resolvedSource = sourcePath.toAbsolutePath();
            if (!Files.exists(resolvedSource)) {
                throw new IllegalArgumentException("Backup file does not exist: " + resolvedSource);
            }
            if (resolvedSource.equals(dbPath)) {
                initializeSchema();
                return;
            }
            Files.copy(resolvedSource, dbPath, StandardCopyOption.REPLACE_EXISTING);
            initializeSchema();
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Failed to restore database from " + sourcePath, e);
        }
    }
}