# Smart Water Conservation and Consumption Monitoring System (Campus Water Audit App)

A desktop water-audit application built with **Java 21**, **JavaFX**, and **SQLite** to monitor campus water consumption across hostels, laboratories, canteens, and academic departments, flag possible usage anomalies, and generate actionable conservation reports (supporting **SDG 6** and **SDG 12**).

---

## Features
- **Buildings & Meters:** Register campus buildings (`HOSTEL`, `LAB`, `CANTEEN`, `DEPARTMENT`), search and filter by area type, add meters, and toggle active/inactive meter status.
- **Meter Readings & Validation:** Record, edit, and delete dated cumulative readings with inline validation (rejects negative values, future dates, duplicates, readings lower than previous, and edits exceeding the next reading) plus confirmation prompts.
- **Consumption Analysis:** Computes daily, weekly (7-day), monthly, and month-to-date usage from cumulative readings; spreads multi-day reading gaps evenly; ranks buildings; and displays daily/weekly/monthly trend and comparison charts.
- **Possible Anomaly Detection:** Compares daily consumption against the trailing $N$-day average (default `7` days) and flags **possible anomalies** when usage exceeds the configurable threshold (default `30%`). Handles first readings, equal readings, and zero-average baselines safely.
- **Audit History:** Automatically logs every `ADDED`, `EDITED`, and `DELETED` reading inside the same SQLite transaction.
- **Reports, CSV Export & Print View:** Generates range-based reports with building totals, highest-use areas, possible anomalies, and tailored conservation suggestions (`RecommendationService`), with RFC-4180 CSV export, black-on-white HTML print view, and JavaFX `PrinterJob` printing.
- **CSV Meter Import (Simulated Feed):** Imports `meterCode,readingDate,value,note` CSV files through `ValidationService`, reporting per-row acceptance and rejection reasons.
- **Demo Mode & Database Maintenance:** One-click sample campus dataset (`is_demo` flagged and cleanly removable), plus SQLite backup and restore.

---

## Architecture Overview
The application follows a layered design where the UI never touches SQL directly:

```text
src/main/java/
  app/          MainApp.java (JavaFX entry point)
  ui/           AppShell, views (8 screens), charts, CSS, UiDataSource / LiveDataSource
  report/       Report, ReportService, CsvExporter, PrintView, CsvReadingImporter
  service/      ValidationService, ConsumptionService, AnomalyService, RecommendationService
  model/        Building, Meter (+ area subclasses), Reading, Alert, AuditEntry, AreaType, InvalidReadingException
  repository/   Database, BuildingRepository, MeterRepository, ReadingRepository, AlertRepository, AuditRepository, DemoDataLoader
src/test/java/
  repository/   DataLayerTest
  service/      ValidationServiceTest, ConsumptionServiceTest, AnomalyAndRecommendationServiceTest
  report/       ReportAndExportTest
  ui/data/      UiDataSourceIntegrationTest
docs/
  PROJECT_DOCUMENTATION.md
  TEST_PLAN.md
  DEMO_SCRIPT.md
```

See [docs/PROJECT_DOCUMENTATION.md](docs/PROJECT_DOCUMENTATION.md) for the complete project write-up (technology stack, architecture, database schema, worked calculation/anomaly formulas, and Java OOP concept mapping).

---

## Setup & Run Steps

### Prerequisites
- **JDK 21+**
- **Apache Maven 3.9+**

### Build & Run
1. Clone the repository:
   ```bash
   git clone https://github.com/varunrajeshcs25-2819/Java-Project.git
   cd Java-Project
   ```
2. Run unit and integration tests:
   ```bash
   mvn test
   ```
3. Launch the JavaFX desktop application:
   ```bash
   mvn javafx:run
   ```
On first launch, SQLite initializes `water_audit.db` automatically. You can populate sample campus data in **Settings → Load demo data**.

---

## User Guide (Quick Overview)
1. **Dashboard:** View today's usage, month-to-date total, recent possible anomalies, top-consuming building, and 30-day trend/building charts.
2. **Buildings & Meters:** Add/edit/delete buildings, inspect installed meters, add new meter codes, and toggle meter active status.
3. **Readings:** Filter by date range, building, or search text; add or double-click to edit readings; or click **Import CSV** to ingest simulated meter feeds.
4. **Analysis:** Toggle **Daily / Weekly / Monthly** views and compare buildings against the previous period.
5. **Alerts:** Inspect days flagged as **possible anomalies** with numeric explanations (actual vs. baseline average and percentage increase).
6. **Reports:** Select a date range, click **Generate report**, review building totals, highest-use areas, alerts, and conservation suggestions, then click **Export CSV**, **Print view**, or **Print**.
7. **History:** Audit all `ADDED`, `EDITED`, and `DELETED` reading events.
8. **Settings:** Tune the anomaly threshold (`%`) and baseline window (`days`), load/remove demo data, and back up or restore `water_audit.db`.

---

## Limitations & Future Work
- **Manual & Simulated Feed Only:** Readings are entered manually or imported via CSV (`CsvReadingImporter`); the app does not claim live IoT sensor connectivity.
- **Future Work:** Direct IoT/AMR ultrasonic flow-meter telemetry via MQTT/REST ingestion, automated scheduled anomaly notifications, multi-user role authentication, and occupancy-normalized per-capita consumption metrics.
