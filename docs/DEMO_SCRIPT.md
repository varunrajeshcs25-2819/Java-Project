# 5-Minute Campus Water Audit Demo Script

## Preparation Before Demo
1. Launch the app (`mvn javafx:run`).
2. Ensure a clean starting database or open **Settings** ready to load demo data.
3. Keep a small sample CSV file handy (e.g., `MTR-001,2026-12-02,750000,Morning check`) for the optional CSV import step.

---

## Walkthrough (5 Minutes)

### 1. Load Demo Data & Overview (1 min)
- Open **Settings** and click **Load demo data**.
- Point out the **"Sample data"** badge in the top bar (confirming sample data is clearly labelled) and the configurable anomaly threshold (`30%`) and baseline window (`7 days`).
- Switch to **Dashboard** (`Ctrl+1`): walk through the 4 summary cards (**Today's consumption**, **Month to date**, **Possible anomalies**, **Top-consuming building**), the 30-day trend line chart, and the building comparison bar chart.

### 2. Buildings, Meters & Live Validation (1.5 min)
- Open **Buildings & Meters** (`Ctrl+2`): filter by **Hostel** / **Lab** / **Canteen** / **Department**, select a building to inspect its meters, and show active/inactive status toggling.
- Open **Readings** (`Ctrl+3`):
  1. Attempt to enter a **negative reading** or a reading **lower than the previous value** — show the clear inline validation error (`ValidationService` + `InvalidReadingException`) preventing bad data.
  2. Enter a valid reading — show it appear in the table with calculated daily usage.
  3. Double-click a reading, edit its value, confirm the prompt, and open **History** (`Ctrl+7`) to show the transactional `ADDED` / `EDITED` audit log.

### 3. Analysis & Possible Anomalies (1 min)
- Open **Analysis** (`Ctrl+4`): toggle **Daily / Weekly / Monthly** views and compare buildings against the prior period.
- Open **Alerts** (`Ctrl+5`): select a flagged event and read the explanation text — emphasize that alerts are always reported as **possible anomalies** (with actual vs. recent baseline average and percentage increase), never "confirmed leaks".

### 4. Reports, CSV Export & Print View (1 min)
- Open **Reports** (`Ctrl+6`): select **This month**, click **Generate report**.
- Show the building totals table, **Highest-use areas**, **Possible anomalies** section + disclaimer, and **Conservation suggestions** tailored to campus area types.
- Click **Export CSV** to save the RFC-4180 CSV file, and click **Print view** to open the black-on-white print-friendly HTML report.

### 5. Team Summary (30 sec)
- **Hamsini (UI):** JavaFX shell, 8 views, charts, CSS, inline validation & confirmations.
- **Varun (Data):** SQLite schema, PreparedStatements, transactional audit log, demo loader, backup/restore.
- **Uttam (Domain & Analysis):** Models, `ValidationService`, cumulative + gap-aware `ConsumptionService`, `AnomalyService`, `RecommendationService`.
- **Anna (Reports & Quality):** `ReportService`, `CsvExporter`, `PrintView`, `CsvReadingImporter`, test plan, JUnit tests, docs.
