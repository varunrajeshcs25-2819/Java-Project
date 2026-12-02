# Smart Water Conservation & Consumption Monitoring System — Final Project Documentation

## 1. Project Overview
The **Campus Water Audit App** is a desktop application designed to monitor water consumption across different blocks of a college campus—**hostels, laboratories, canteens, and academic departments**—detect unusual usage spikes early, and generate actionable conservation reports (**UN SDG 6: Clean Water and Sanitation** and **SDG 12: Responsible Consumption and Production**).

Instead of claiming live hardware IoT telemetry, the application uses a transparent, practical workflow:
- Manual dated cumulative meter reading entry and editing (with strict validation and transactional audit history)
- Optional **CSV meter-feed import** (`CsvReadingImporter`) simulating batch meter uploads
- One-click **Demo Mode** (`DemoDataLoader`) with 8 buildings, 12 meters, and 75 days of realistic readings including deliberate anomaly spikes

---

## 2. Technology Stack

| Layer | Technology / Library | Version / Notes |
|---|---|---|
| Language & Runtime | **Java (OpenJDK)** | Java 21 (`--release 21`) |
| Desktop GUI | **JavaFX** (`javafx-controls`, `javafx-fxml`) | `21.0.13.1` + custom stylesheet (`styles/app.css`) |
| Relational Database | **SQLite** (`org.xerial:sqlite-jdbc`) | `3.54.1.0`, local file `water_audit.db` |
| Build & Execution | **Apache Maven** | `pom.xml` (`maven-compiler-plugin 3.13.0`, `javafx-maven-plugin 0.0.8`, `maven-surefire-plugin 3.5.2`) |
| Testing | **JUnit Jupiter** (`junit-jupiter`) | `5.11.4` (17 unit & integration tests across 6 suites) |
| Concurrency | `java.util.concurrent.ExecutorService` | Fixed thread pools for parallel meter breakdowns & anomaly detection |
| Printing & Export | `javafx.print.PrinterJob`, `java.nio.file`, HTML5 | RFC-4180 CSV export, HTML print view, native printer dialog |

---

## 3. System Architecture & Package Structure

The codebase enforces strict separation of concerns: **UI controllers and views never write SQL directly**. All persistence goes through JDBC repositories (`repository/`), all calculations and rules live in domain services (`service/`), and all reporting/import/export lives in `report/`.

```mermaid
flowchart LR
    UI["JavaFX UI (app.MainApp, ui.AppShell, ui.views.*)"] --> DS["ui.data.UiDataSource (LiveDataSource / MockDataSource)"]
    DS --> Services["Domain & Analysis (service.*)"]
    DS --> Reports["Reporting & CSV (report.*)"]
    DS --> Repos["Data Layer (repository.*)"]
    Reports --> Services
    Reports --> Repos
    Services --> Repos
    Repos --> DB["SQLite (water_audit.db)"]
```

### Package Breakdown

| Package | Key Classes | Owner | Responsibility |
|---|---|---|---|
| `app` | `MainApp` | Hamsini | JavaFX application entry point, window setup, stylesheet loading |
| `ui` | `AppShell`, `Page`, `UiConstants`, `UiFormat`, `Charts`, `Components`, `Fields`, 8 views, `UiDataSource`, `LiveDataSource`, `MockDataSource`, `Meters` | Hamsini | Sidebar navigation, 8 screens, charts, CSS styling, inline validation, confirmations, demo badge |
| `model` | `AreaType`, `Building`, `Meter`, `HostelMeter`, `LabMeter`, `CanteenMeter`, `DepartmentMeter`, `Reading`, `Alert`, `AuditEntry`, `InvalidReadingException` | Uttam | Domain entities, area-specific meter inheritance, custom validation exception |
| `service` | `ValidationService`, `ValidationResult`, `ConsumptionCalculator`, `ConsumptionService`, `TrendPoint`, `DailyUsageRecord`, `BuildingConsumption`, `AnomalyService`, `RecommendationService`, `Recommendation` | Uttam | Reading/entity validation, cumulative usage & gap math, building comparison, anomaly rules, conservation tips |
| `repository` | `Database`, `BuildingRepository`, `MeterRepository`, `ReadingRepository`, `AlertRepository`, `AuditRepository`, `DemoDataLoader` | Varun | SQLite schema, `PreparedStatement` CRUD, transactional `audit_log`, settings, demo data, backup/restore |
| `report` | `Report`, `ReportService`, `CsvExporter`, `PrintView`, `CsvReadingImporter` | Anna | Audit report assembly, RFC-4180 CSV export, HTML/PrinterJob print view, CSV meter-feed import |
| `test` | `DataLayerTest`, `ValidationServiceTest`, `ConsumptionServiceTest`, `AnomalyAndRecommendationServiceTest`, `ReportAndExportTest`, `UiDataSourceIntegrationTest` | Team / Anna | 17 automated JUnit 5 tests covering data, domain edge cases, reports, and live/mock data sources |

---

## 4. Database Design (`repository.Database`)

SQLite initializes `water_audit.db` automatically on first run with `PRAGMA foreign_keys = ON;` and six tables:

1. **`buildings`**: `id`, `name`, `area_type` (`CHECK IN ('HOSTEL','LAB','CANTEEN','DEPARTMENT')`), `notes`, `is_demo`
2. **`meters`**: `id`, `building_id` (FK -> `buildings(id) ON DELETE CASCADE`), `meter_code` (`UNIQUE`), `unit` (`'litres'`), `active`, `is_demo`
3. **`readings`**: `id`, `meter_id` (FK -> `meters(id) ON DELETE CASCADE`), `reading_date`, `value` (`CHECK (value >= 0)`), `recorded_at`, `note`, `is_demo`, `UNIQUE (meter_id, reading_date)`
4. **`alerts`**: `id`, `meter_id`, `building_id`, `alert_date`, `actual_use`, `baseline_use`, `percent_increase`, `status`, `is_demo`
5. **`audit_log`**: `id`, `reading_id`, `action` (`CHECK IN ('ADDED','EDITED','DELETED')`), `old_value`, `new_value`, `changed_at`, `is_demo`
6. **`settings`**: `setting_key` (`PRIMARY KEY`), `setting_value` (persists `anomaly_threshold_percent = 30.0` and `anomaly_baseline_days = 7`)

**Data Integrity Highlights:**
- Every SQL statement uses **`PreparedStatement`** (no string-concatenated SQL values).
- **`ReadingRepository`** wraps reading inserts, updates, and deletes together with `audit_log` writes inside a single database transaction (`conn.setAutoCommit(false)` / `commit()` / `rollback()`).
- **`Database.backupDatabase(Path)`** uses SQLite `VACUUM INTO` for a clean, consistent snapshot and guards against overwriting the active database file.

---

## 5. How the Core Logic Works

### 5.1 Reading Validation (`ValidationService`)
Before saving or updating a reading, `ValidationService` checks:
- Non-null reading, valid existing meter, non-null date, and `readingDate <= today`.
- Finite, non-negative value (`value >= 0`).
- No duplicate reading for the same `(meterId, readingDate)` (excluding the edited row itself when updating).
- Monotonic cumulative order:
  - Must be $\ge$ the latest earlier reading for that meter (equal values are allowed for zero-usage days).
  - Must be $\le$ the earliest later reading for that meter (prevents edits or backdated inserts from breaking chronological totals).
- Failures return human-readable messages via `ValidationResult` for inline UI display or throw `InvalidReadingException` with a typed `Reason`.

### 5.2 Cumulative Consumption & Gap Handling (`ConsumptionService`)
Campus water meters record **cumulative** totals (litres).

1. **Consecutive days:**
   $$\text{Daily Usage}(d) = \text{Reading}(d) - \text{Reading}(d - 1)$$
   The very first reading for a meter establishes the starting baseline counter (`0.0 L` usage on that first date).
2. **Multi-day gaps:**
   If readings are skipped (e.g., over a weekend), say `1,400 L` on Nov 12 and `2,300 L` on Nov 15 ($\Delta = 900\text{ L}$ across $3$ days):
   $$\text{Per-Day Usage} = \frac{2300 - 1400}{3} = 300\text{ L/day}$$
   attributed evenly to Nov 13, Nov 14, and Nov 15 with `estimatedFromGap = true`. This keeps weekly, monthly, and range totals mathematically exact without creating false single-day spikes.
3. **Aggregations:** `ConsumptionService` computes today's total, rolling 7-day weekly usage, monthly and month-to-date totals, ranked building comparisons with campus share %, area-type totals, and continuous daily `TrendPoint` lists. Breakdowns across multiple meters are computed concurrently using a bounded `ExecutorService`.

### 5.3 Possible Anomaly Detection (`AnomalyService`)
For a target date $d$ and meter $m$:
1. Compute the day's usage $\text{actualUse} = \text{DailyUsage}(m, d)$.
2. Collect measured consumption days in the preceding window $[d - N, d - 1]$ (default $N = 7$ days, configurable in Settings).
3. **Safety / edge-case guards:**
   - Ignore if there are fewer than `minHistoryDays` ($3$) prior consumption days.
   - Ignore if `actualUse <= 0` or `baselineAverage <= 0` (prevents division by zero / `Infinity` after idle periods or equal readings).
4. Compute percentage increase:
   $$\text{percentIncrease} = \frac{\text{actualUse} - \text{baselineAverage}}{\text{baselineAverage}} \times 100$$
5. Flag **`POSSIBLE_ANOMALY`** if $\text{percentIncrease} > \text{thresholdPercent}$ (default $30\%$).

**Worked Example:**
- Suppose Hostel Meter `MTR-001` averaged $8,000\text{ L/day}$ over the last 7 days, and today's cumulative jump is $12,000\text{ L}$.
- $\text{percentIncrease} = \frac{12000 - 8000}{8000} \times 100 = 50.0\%$.
- Since $50.0\% > 30.0\%$, it flags a **Possible anomaly** with explanation:
  > *"Possible anomaly for Cauvery Hostel (MTR-001) on 2026-11-28: daily usage of 12000.0 L was 50.0% above the 7-day average of 8000.0 L (threshold: 30.0%)."*
- Alerts are always presented as **possible anomalies** requiring physical inspection, never as "confirmed leaks".

### 5.4 Conservation Recommendations & Reporting (`RecommendationService`, `report.*`)
- **`RecommendationService`** maps each `AreaType` to practical campus actions (e.g., overhead tank overflow & night-time flow audits for **Hostels**; closed-loop condenser cooling for **Labs**; two-sink dishwashing & RO reject reuse for **Canteens**; washroom flush-timer & cooler checks for **Departments**) and highlights active anomalies or high-volume buildings.
- **`ReportService.generate(from, to)`** assembles a complete `Report` object consumed by:
  - **`ReportsView`** (on-screen tables, cards, and suggestions)
  - **`CsvExporter`** (escaped multi-section CSV)
  - **`PrintView`** (black-on-white HTML report and JavaFX `PrinterJob` print scaling)

---

## 6. Java Concepts Demonstrated

| Concept | Where Used |
|---|---|
| **Classes & Objects** | `Building`, `Meter`, `Reading`, `Alert`, `AuditEntry`, `Report`, `Recommendation` |
| **Inheritance & Overriding** | `HostelMeter`, `LabMeter`, `CanteenMeter`, `DepartmentMeter` extending `Meter` and overriding `getCategoryLabel()`, `getDefaultAnomalyThresholdPercent()`, and `toString()` |
| **Interfaces** | `ConsumptionCalculator` (`ConsumptionService`), `UiDataSource` (`LiveDataSource`, `MockDataSource`) |
| **Method Overloading** | `ConsumptionService.dailyUsage(...)`, `weeklyUsage(...)`, `monthlyUsage(...)`, `trend(...)`; `ValidationService.validate(...)`; `AnomalyService.formatAlertExplanation(...)` |
| **`static` & `final` Constants** | `DEFAULT_THRESHOLD_PERCENT`, `DEFAULT_BASELINE_DAYS`, `STATUS_POSSIBLE_ANOMALY`, `DAYS_IN_WEEK_WINDOW`, `UiConstants.*` |
| **Collections & Streams** | `List`, `Map`, `EnumMap`, `NavigableMap`/`TreeMap`, `Set`, `Comparator` sorting/ranking |
| **Multithreading** | `ExecutorService` in `ConsumptionService` and `AnomalyService`; JavaFX background `Task` workers in `BaseView` |
| **Custom Exceptions** | `InvalidReadingException` with `Reason` enum |
| **File Handling** | `CsvExporter`, `CsvReadingImporter`, `PrintView` (HTML temp file), `Database.backupDatabase` / `restoreDatabase` |
| **GUI & JDBC** | JavaFX 21 desktop UI (`ui.*`) + SQLite JDBC (`repository.*`) |

---

## 7. Build, Test, and Run

```bash
# Run all 17 unit & integration tests
mvn test

# Launch the JavaFX desktop application
mvn javafx:run
```

See also:
- [TEST_PLAN.md](file:///c:/Users/vigil/OneDrive/Desktop/Java-Project/docs/TEST_PLAN.md) — Automated & manual test case matrix
- [DEMO_SCRIPT.md](file:///c:/Users/vigil/OneDrive/Desktop/Java-Project/docs/DEMO_SCRIPT.md) — 5-minute walkthrough script for presentation

---

## 8. Limitations & Future Work
- **Manual + Simulated CSV Feed:** Readings are currently logged manually or imported from CSV files (`CsvReadingImporter`); no physical IoT sensor hardware is attached.
- **Future Work:** Direct IoT smart flow-meter ingestion via MQTT/REST, per-capita normalization by building occupancy/student count, scheduled anomaly digests, and role-based authentication.
