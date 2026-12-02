# Campus Water Audit App — Test Plan & Test Cases

## Automated JUnit 5 Test Suites
- [DataLayerTest.java](file:///c:/Users/vigil/OneDrive/Desktop/Java-Project/src/test/java/repository/DataLayerTest.java)
- [ValidationServiceTest.java](file:///c:/Users/vigil/OneDrive/Desktop/Java-Project/src/test/java/service/ValidationServiceTest.java)
- [ConsumptionServiceTest.java](file:///c:/Users/vigil/OneDrive/Desktop/Java-Project/src/test/java/service/ConsumptionServiceTest.java)
- [AnomalyAndRecommendationServiceTest.java](file:///c:/Users/vigil/OneDrive/Desktop/Java-Project/src/test/java/service/AnomalyAndRecommendationServiceTest.java)
- [ReportAndExportTest.java](file:///c:/Users/vigil/OneDrive/Desktop/Java-Project/src/test/java/report/ReportAndExportTest.java)

---

## Core Test Case Matrix

| ID | Scenario | Input / Action | Expected Outcome | Verification |
|----|----------|----------------|------------------|--------------|
| TC-01 | Valid reading entry | Cumulative reading $\ge$ previous reading on non-future date | Accepted, saved to SQLite, `ADDED` audit entry created | `DataLayerTest`, `ValidationServiceTest` |
| TC-02 | Negative reading | Reading value `-10.0` | Rejected with `NEGATIVE_VALUE` and readable message | `ValidationServiceTest`, SQLite `CHECK (value >= 0)` |
| TC-03 | Lower than previous reading | Previous `1000`, new `950` on later date | Rejected with `LOWER_THAN_PREVIOUS` citing `1000` | `ValidationServiceTest` |
| TC-04 | Equal consecutive reading | Previous `1000`, new `1000` on later date | Accepted; daily consumption computed as `0.0 L` | `ValidationServiceTest`, `ConsumptionServiceTest` |
| TC-05 | Edit reading bounds | Readings `1000`, `1500`, `2000`; edit middle to `900` or `2200` | Rejected (`LOWER_THAN_PREVIOUS` / `HIGHER_THAN_NEXT`); `1750` accepted with `EDITED` audit entry | `ValidationServiceTest`, `DataLayerTest` |
| TC-06 | Duplicate meter/date or future date | Reading on existing date or `today + 1` | Rejected (`DUPLICATE_DATE` / `FUTURE_DATE`) | `ValidationServiceTest`, SQLite `UNIQUE` |
| TC-07 | Multi-day reading gap | `1000` on Nov 12, `2300` on Nov 15 | Delta `900 L` spread evenly as `300 L/day` across Nov 13–15 (`estimatedFromGap = true`) | `ConsumptionServiceTest` |
| TC-08 | Empty database | Launch / generate report with zero readings | Views show empty states; `ReportService.generate` returns `0` totals, no crash | `ReportAndExportTest` |
| TC-09 | Anomaly edge cases (first reading, zero avg) | Only 1 reading, or 5 days of `0` delta followed by `500 L` | Returns `Optional.empty()` safely; no `ArithmeticException` or `Infinity` | `AnomalyAndRecommendationServiceTest` |
| TC-10 | Anomaly trigger & wording | 7-day avg `1000 L`, day 8 `1250 L` (+25%) at 30% vs 20% threshold | Not flagged at 30%; flagged as `POSSIBLE_ANOMALY` at 20% with "Possible anomaly" explanation | `AnomalyAndRecommendationServiceTest` |
| TC-11 | CSV special characters | Building name `Cauvery, "North" Hostel` | Exported CSV wraps and escapes quotes as `"Cauvery, ""North"" Hostel"` | `ReportAndExportTest` |
| TC-12 | CSV simulated feed import | 6 CSV rows (2 valid, negative, lower, duplicate, unknown meter) | 2 accepted & persisted; 4 rejected with line-by-line reasons | `ReportAndExportTest` |
| TC-13 | Backup, restore, meter update, demo clear | Load demo data, toggle meter inactive, backup, remove demo, restore | Demo flag flips cleanly; restore brings back buildings & meters | `DataLayerTest` |
