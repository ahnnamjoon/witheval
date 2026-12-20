package kr.visitkorea.witheval.web;

public final class LatencyDisplay {

    private LatencyDisplay() {}

    public static String seconds(Long latencyMs) {
        if (latencyMs == null) {
            return "-";
        }
        return String.format("%.2f", latencyMs / 1000.0);
    }

    public static String seconds(long latencyMs) {
        return String.format("%.2f", latencyMs / 1000.0);
    }
}