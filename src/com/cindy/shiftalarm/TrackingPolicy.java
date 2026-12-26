package com.cindy.shiftalarm;

/** A passive or active sample can change attendance only if its accuracy clears the boundary. */
final class TrackingPolicy {
    private long latest = -1;
    int sample(long elapsed, long fix, float distance, float radius, float accuracy, int previous) {
        if (fix <= latest || fix > elapsed + 1000 || elapsed - fix > 45_000L
                || !Float.isFinite(distance) || !Float.isFinite(accuracy) || accuracy <= 0) return -1;
        latest = fix;
        float edge = distance - radius;
        if (Math.abs(edge) <= Math.max(10, accuracy)) return -1;
        if (accuracy > Math.min(100, radius * 0.7f) && (edge < 0 || (previous==1 && edge < 1000))) return -1;
        return edge < 0 ? 1 : 0;
    }
}
