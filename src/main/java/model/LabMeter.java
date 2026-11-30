package model;

public class LabMeter extends Meter {
    public static final double LAB_THRESHOLD_PERCENT = 35.0;

    public LabMeter() {
        super();
    }

    public LabMeter(int id, int buildingId, String meterCode, String unit, boolean active) {
        super(id, buildingId, meterCode, unit, active);
    }

    @Override
    public String getCategoryLabel() {
        return AreaType.LAB.name();
    }

    @Override
    public double getDefaultAnomalyThresholdPercent() {
        return LAB_THRESHOLD_PERCENT;
    }

    @Override
    public String toString() {
        return super.toString() + " [Lab]";
    }
}
