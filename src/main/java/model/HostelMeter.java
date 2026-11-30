package model;

public class HostelMeter extends Meter {
    public static final double HOSTEL_THRESHOLD_PERCENT = 25.0;

    public HostelMeter() {
        super();
    }

    public HostelMeter(int id, int buildingId, String meterCode, String unit, boolean active) {
        super(id, buildingId, meterCode, unit, active);
    }

    @Override
    public String getCategoryLabel() {
        return AreaType.HOSTEL.name();
    }

    @Override
    public double getDefaultAnomalyThresholdPercent() {
        return HOSTEL_THRESHOLD_PERCENT;
    }

    @Override
    public String toString() {
        return super.toString() + " [Hostel]";
    }
}
