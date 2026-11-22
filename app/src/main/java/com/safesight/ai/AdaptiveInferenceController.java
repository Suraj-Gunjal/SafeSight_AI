package com.safesight.ai;

import java.util.List;

public class AdaptiveInferenceController {
    private volatile InferenceMode mode = InferenceMode.IDLE;
    private long lastInferenceStartedAt;

    public boolean tryAcquire(long now) {
        long interval = 1000L / mode.targetFps;
        if (now - lastInferenceStartedAt < interval) return false;
        lastInferenceStartedAt = now;
        return true;
    }

    public void update(List<TrackedObject> tracks) {
        InferenceMode next = InferenceMode.IDLE;
        for (TrackedObject track : tracks) {
            if (track.riskLevel == RiskLevel.HIGH || track.riskLevel == RiskLevel.CRITICAL) {
                next = InferenceMode.HIGH_RISK;
                break;
            }
            if (track.zone == ZoneType.RESTRICTED || track.zone == ZoneType.HAZARD || !track.movement.equals("STATIONARY")) {
                next = InferenceMode.ACTIVE;
            }
        }
        mode = next;
    }

    public InferenceMode getMode() {
        return mode;
    }
}
