package com.safesight.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.PointF;

import java.util.ArrayList;
import java.util.List;

public class RiskEngine {
    private final SharedPreferences preferences;

    public RiskEngine(Context context) {
        preferences = context.getSharedPreferences("safesight_risk", Context.MODE_PRIVATE);
    }

    public RiskResult calculate(TrackedObject track, int imageWidth, int imageHeight, ZoneManager zones, long now) {
        int score = 0;
        List<String> reasons = new ArrayList<>();
        if (track.zone == ZoneType.WARNING) {
            score += get("warning_weight", 20);
            reasons.add("Warning zone");
        } else if (track.zone == ZoneType.RESTRICTED) {
            score += get("restricted_weight", 40);
            reasons.add("Restricted zone");
        } else if (track.zone == ZoneType.HAZARD) {
            score += get("hazard_weight", 50);
            reasons.add("Hazard zone");
        }
        if (track.zone != null && track.zoneEnteredAt > 0
                && now - track.zoneEnteredAt >= zones.getDwellThresholdSeconds(track.zone) * 1000L
                && zones.getDwellThresholdSeconds(track.zone) > 0) {
            score += get("dwell_weight", 20);
            reasons.add("Dwell threshold exceeded");
        }
        if (track.movement.startsWith("TOWARD RESTRICTED") || track.movement.startsWith("TOWARD HAZARD")) {
            score += get("trajectory_weight", 20);
            reasons.add(track.movement.equals("TOWARD HAZARD") ? "Moving toward hazard" : "Moving toward restricted area");
        }
        if (track.zone != ZoneType.HAZARD && isNearHazard(track, imageWidth, imageHeight, zones)) {
            score += get("proximity_weight", 15);
            reasons.add("Near hazard");
        }
        score = Math.min(get("score_cap", 100), score);
        return new RiskResult(score, levelFor(score), reasons);
    }

    public int getVerificationThreshold() {
        return get("verification_threshold", 60);
    }

    public void setVerificationThreshold(int score) {
        preferences.edit().putInt("verification_threshold", Math.max(0, Math.min(100, score))).apply();
    }

    public void setHazardProximity(float normalizedDistance) {
        preferences.edit().putFloat("hazard_proximity", Math.max(0f, Math.min(1f, normalizedDistance))).apply();
    }

    public void setWeight(String key, int value) {
        preferences.edit().putInt(key, Math.max(0, value)).apply();
    }

    public int getWeight(String key, int defaultValue) {
        return get(key, defaultValue);
    }

    private boolean isNearHazard(TrackedObject track, int width, int height, ZoneManager zones) {
        SafetyZone hazard = zones.getZone(ZoneType.HAZARD);
        PointF point = track.getLatestPosition();
        if (hazard == null || point == null) return false;
        float x = point.x / width;
        float y = point.y / height;
        float dx = Math.max(hazard.bounds.left - x, Math.max(0f, x - hazard.bounds.right));
        float dy = Math.max(hazard.bounds.top - y, Math.max(0f, y - hazard.bounds.bottom));
        return Math.sqrt(dx * dx + dy * dy) <= getProximityDistance();
    }

    private float getProximityDistance() {
        return preferences.getFloat("hazard_proximity", 0.12f);
    }

    private int get(String key, int defaultValue) {
        return preferences.getInt(key, defaultValue);
    }

    private RiskLevel levelFor(int score) {
        if (score >= 80) return RiskLevel.CRITICAL;
        if (score >= 60) return RiskLevel.HIGH;
        if (score >= 30) return RiskLevel.MEDIUM;
        return RiskLevel.LOW;
    }
}
