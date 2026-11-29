package model;

import java.time.LocalDate;

public class Alert {
    private int id;
    private int meterId;
    private int buildingId;
    private LocalDate date;
    private double actualUse;
    private double baselineUse;
    private double percentIncrease;
    private String status;

    public Alert() {
    }

    public Alert(int id, int meterId, int buildingId, LocalDate date,
                 double actualUse, double baselineUse, double percentIncrease, String status) {
        this.id = id;
        this.meterId = meterId;
        this.buildingId = buildingId;
        this.date = date;
        this.actualUse = actualUse;
        this.baselineUse = baselineUse;
        this.percentIncrease = percentIncrease;
        this.status = status;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getMeterId() {
        return meterId;
    }

    public void setMeterId(int meterId) {
        this.meterId = meterId;
    }

    public int getBuildingId() {
        return buildingId;
    }

    public void setBuildingId(int buildingId) {
        this.buildingId = buildingId;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public double getActualUse() {
        return actualUse;
    }

    public void setActualUse(double actualUse) {
        this.actualUse = actualUse;
    }

    public double getBaselineUse() {
        return baselineUse;
    }

    public void setBaselineUse(double baselineUse) {
        this.baselineUse = baselineUse;
    }

    public double getPercentIncrease() {
        return percentIncrease;
    }

    public void setPercentIncrease(double percentIncrease) {
        this.percentIncrease = percentIncrease;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    @Override
    public String toString() {
        return date + " [" + status + "] +" + String.format("%.1f%%", percentIncrease);
    }
}