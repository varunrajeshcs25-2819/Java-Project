package repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import model.Alert;
import model.AreaType;
import model.Building;
import model.Meter;
import model.Reading;

public class DemoDataLoader {
    private final Database database;
    private final BuildingRepository buildingRepository;
    private final MeterRepository meterRepository;
    private final ReadingRepository readingRepository;
    private final AlertRepository alertRepository;

    public DemoDataLoader(Database database) {
        this.database = database;
        this.buildingRepository = new BuildingRepository(database);
        this.meterRepository = new MeterRepository(database);
        this.readingRepository = new ReadingRepository(database);
        this.alertRepository = new AlertRepository(database);
    }

    public void loadDemoData() {
        removeDemoData();

        record BuildingSpec(String name, AreaType type, String notes, double baseDailyUse) {}
        List<BuildingSpec> specs = List.of(
            new BuildingSpec("Cauvery Hostel Block A", AreaType.HOSTEL, "Main men's hostel", 18000),
            new BuildingSpec("Sharavathi Hostel Block B", AreaType.HOSTEL, "Senior residence wing", 15500),
            new BuildingSpec("Fluid Mechanics & Hydraulics Lab", AreaType.LAB, "Recirculation and test rigs", 9500),
            new BuildingSpec("Chemistry & Environmental Lab", AreaType.LAB, "Distillation and cooling lines", 7200),
            new BuildingSpec("Central Student Canteen", AreaType.CANTEEN, "Kitchen prep and dishwashing", 11000),
            new BuildingSpec("North Dining Hall", AreaType.CANTEEN, "Breakfast and lunch service", 8400),
            new BuildingSpec("Computer Science Department", AreaType.DEPARTMENT, "Academic block and server room", 6200),
            new BuildingSpec("Mechanical Engineering Block", AreaType.DEPARTMENT, "Lecture halls and workshops", 7800)
        );

        List<Meter> createdMeters = new ArrayList<>();
        List<Building> createdBuildings = new ArrayList<>();

        int meterCounter = 1;
        for (BuildingSpec spec : specs) {
            Building b = buildingRepository.save(
                new Building(0, spec.name(), spec.type(), spec.notes()),
                true
            );
            createdBuildings.add(b);

            int metersForBuilding = (createdBuildings.size() <= 4) ? 2 : 1;
            for (int m = 0; m < metersForBuilding; m++) {
                String code = String.format("MTR-%03d", meterCounter++);
                Meter meter = meterRepository.save(
                    new Meter(0, b.getId(), code, "litres", true),
                    true
                );
                createdMeters.add(meter);
            }
        }

        int days = 75;
        LocalDate startDate = LocalDate.now().minusDays(days - 1);

        for (int idx = 0; idx < createdMeters.size(); idx++) {
            Meter meter = createdMeters.get(idx);
            Building building = createdBuildings.stream()
                .filter(b -> b.getId() == meter.getBuildingId())
                .findFirst()
                .orElseThrow();

            double baseUse = (idx % 2 == 0) ? 7500.0 : 5200.0;
            double cumulative = 100_000.0 + (idx * 25_000.0);

            for (int d = 0; d < days; d++) {
                LocalDate date = startDate.plusDays(d);
                double dailyDelta = baseUse + ((d % 7) * 180.0);

                boolean isSpike = (idx == 0 && (d == 68 || d == 73)) || (idx == 2 && d == 71);
                if (isSpike) {
                    double baseline = baseUse + 400.0;
                    double spikedUse = baseline * 1.65;
                    cumulative += spikedUse;

                    readingRepository.save(
                        new Reading(0, meter.getId(), date, cumulative, LocalDateTime.now(), "Demo reading (elevated)"),
                        true
                    );

                    double pctIncrease = ((spikedUse - baseline) / baseline) * 100.0;
                    alertRepository.save(
                        new Alert(
                            0,
                            meter.getId(),
                            building.getId(),
                            date,
                            spikedUse,
                            baseline,
                            pctIncrease,
                            "POSSIBLE_ANOMALY"
                        ),
                        true
                    );
                } else {
                    cumulative += dailyDelta;
                    readingRepository.save(
                        new Reading(0, meter.getId(), date, cumulative, LocalDateTime.now(), "Demo reading"),
                        true
                    );
                }
            }
        }
    }

    public void removeDemoData() {
        String[] deleteSqls = {
            "DELETE FROM audit_log WHERE is_demo = 1",
            "DELETE FROM alerts WHERE is_demo = 1",
            "DELETE FROM readings WHERE is_demo = 1",
            "DELETE FROM meters WHERE is_demo = 1",
            "DELETE FROM buildings WHERE is_demo = 1"
        };

        try (Connection conn = database.getConnection()) {
            conn.setAutoCommit(false);
            try {
                for (String sql : deleteSqls) {
                    try (PreparedStatement ps = conn.prepareStatement(sql)) {
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to remove demo data", e);
        }
    }
}