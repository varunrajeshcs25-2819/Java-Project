package ui.data;

import java.util.List;
import model.AreaType;
import model.CanteenMeter;
import model.DepartmentMeter;
import model.HostelMeter;
import model.LabMeter;
import model.Meter;

/**
 * Creates the right Meter subclass for a building's area type and suggests
 * the next free meter code.
 */
public final class Meters {

    private Meters() {
    }

    public static Meter forAreaType(AreaType type) {
        if (type == null) {
            return new Meter();
        }
        return switch (type) {
            case HOSTEL -> new HostelMeter();
            case LAB -> new LabMeter();
            case CANTEEN -> new CanteenMeter();
            case DEPARTMENT -> new DepartmentMeter();
        };
    }

    public static String nextCode(List<Meter> existing) {
        int max = 0;
        for (Meter m : existing) {
            String code = m.getMeterCode();
            if (code != null && code.startsWith("MTR-")) {
                try {
                    max = Math.max(max, Integer.parseInt(code.substring(4)));
                } catch (NumberFormatException ignored) {
                    // codes in another format are skipped
                }
            }
        }
        return String.format("MTR-%03d", max + 1);
    }
}
