package model;

public class Meter {
    private int id;
    private int buildingId;
    private String meterCode;
    private String unit;
    private boolean active;

    public Meter() {
        this.unit = "litres";
        this.active = true;
    }

    public Meter(int id, int buildingId, String meterCode, String unit, boolean active) {
        this.id = id;
        this.buildingId = buildingId;
        this.meterCode = meterCode;
        this.unit = unit;
        this.active = active;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getBuildingId() {
        return buildingId;
    }

    public void setBuildingId(int buildingId) {
        this.buildingId = buildingId;
    }

    public String getMeterCode() {
        return meterCode;
    }

    public void setMeterCode(String meterCode) {
        this.meterCode = meterCode;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public String getCategoryLabel() {
        return "GENERAL";
    }

    public double getDefaultAnomalyThresholdPercent() {
        return 30.0;
    }

    @Override
    public String toString() {
        return meterCode + " (" + unit + ")";
    }
}