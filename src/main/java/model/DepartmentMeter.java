package model;

public class DepartmentMeter extends Meter {
    public static final double DEPARTMENT_THRESHOLD_PERCENT = 30.0;

    public DepartmentMeter() {
        super();
    }

    public DepartmentMeter(int id, int buildingId, String meterCode, String unit, boolean active) {
        super(id, buildingId, meterCode, unit, active);
    }

    @Override
    public String getCategoryLabel() {
        return AreaType.DEPARTMENT.name();
    }

    @Override
    public double getDefaultAnomalyThresholdPercent() {
        return DEPARTMENT_THRESHOLD_PERCENT;
    }

    @Override
    public String toString() {
        return super.toString() + " [Department]";
    }
}
