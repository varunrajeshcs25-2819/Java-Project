package model;

public class CanteenMeter extends Meter {
    public static final double CANTEEN_THRESHOLD_PERCENT = 30.0;

    public CanteenMeter() {
        super();
    }

    public CanteenMeter(int id, int buildingId, String meterCode, String unit, boolean active) {
        super(id, buildingId, meterCode, unit, active);
    }

    @Override
    public String getCategoryLabel() {
        return AreaType.CANTEEN.name();
    }

    @Override
    public double getDefaultAnomalyThresholdPercent() {
        return CANTEEN_THRESHOLD_PERCENT;
    }

    @Override
    public String toString() {
        return super.toString() + " [Canteen]";
    }
}
