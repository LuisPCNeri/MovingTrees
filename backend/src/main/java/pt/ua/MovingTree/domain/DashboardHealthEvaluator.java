package pt.ua.MovingTree.domain;

import java.math.BigDecimal;

public final class DashboardHealthEvaluator {
    private DashboardHealthEvaluator() {
    }

    public static boolean errorRateExceeded(BigDecimal observed, BigDecimal threshold) {
        return observed != null && observed.compareTo(threshold) >= 0;
    }

    public static boolean telemetryDelayExceeded(BigDecimal observed, BigDecimal threshold) {
        return observed != null && observed.compareTo(threshold) >= 0;
    }
}
