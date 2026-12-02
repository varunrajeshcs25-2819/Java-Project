package repository;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import model.AreaType;
import model.Building;
import model.Meter;
import model.Reading;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DataLayerTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldSaveAndAuditReadingsAndEnforceConstraints() {
        Path dbFile = tempDir.resolve("test_audit.db");
        Database db = new Database(dbFile.toString());
        BuildingRepository buildingRepo = new BuildingRepository(db);
        MeterRepository meterRepo = new MeterRepository(db);
        ReadingRepository readingRepo = new ReadingRepository(db);
        AuditRepository auditRepo = new AuditRepository(db);

        Building b = buildingRepo.save(new Building(0, "North Hostel", AreaType.HOSTEL, "Block 1"));
        Meter m = meterRepo.save(new Meter(0, b.getId(), "M-101", "litres", true));

        Reading r1 = readingRepo.save(new Reading(0, m.getId(), LocalDate.of(2026, 11, 1), 1000.0, LocalDateTime.now(), "Initial"));
        r1.setValue(1250.0);
        readingRepo.update(r1);

        List<Reading> readings = readingRepo.findByMeter(m.getId());
        assertEquals(1, readings.size());
        assertEquals(1250.0, readings.get(0).getValue());
        assertEquals(2, auditRepo.findAll().size());

        Optional<Reading> latestBefore = readingRepo.findLatestBefore(m.getId(), LocalDate.of(2026, 11, 2));
        assertTrue(latestBefore.isPresent());
        assertEquals(1250.0, latestBefore.get().getValue());

        assertThrows(IllegalStateException.class, () ->
            readingRepo.save(new Reading(0, m.getId(), LocalDate.of(2026, 11, 1), 1300.0, LocalDateTime.now(), "Dup"))
        );

        assertThrows(IllegalStateException.class, () ->
            readingRepo.save(new Reading(0, m.getId(), LocalDate.of(2026, 11, 2), -5.0, LocalDateTime.now(), "Negative"))
        );
    }

    @Test
    void shouldLoadAndRemoveDemoDataAndBackupRestore() {
        Path dbFile = tempDir.resolve("demo.db");
        Path backupFile = tempDir.resolve("backup.db");
        Database db = new Database(dbFile.toString());
        BuildingRepository buildingRepo = new BuildingRepository(db);
        MeterRepository meterRepo = new MeterRepository(db);
        DemoDataLoader loader = new DemoDataLoader(db);

        loader.loadDemoData();
        assertTrue(buildingRepo.findAll().size() >= 8);
        assertTrue(meterRepo.findAll().size() >= 12);
        assertTrue(db.hasDemoData());

        Meter firstMeter = meterRepo.findAll().get(0);
        assertTrue(meterRepo.findById(firstMeter.getId()).isPresent());
        firstMeter.setActive(false);
        meterRepo.update(firstMeter);
        assertTrue(meterRepo.findById(firstMeter.getId()).map(m -> !m.isActive()).orElse(false));

        db.setAnomalyBaselineDays(10);
        assertEquals(10, db.getAnomalyBaselineDays());

        assertThrows(IllegalArgumentException.class, () -> db.backupDatabase(dbFile));

        db.backupDatabase(backupFile);
        assertTrue(Files.exists(backupFile));

        loader.removeDemoData();
        assertEquals(0, buildingRepo.findAll().size());
        assertEquals(0, meterRepo.findAll().size());
        assertEquals(false, db.hasDemoData());

        db.restoreDatabase(backupFile);
        assertTrue(buildingRepo.findAll().size() >= 8);
        assertTrue(db.hasDemoData());
    }
}