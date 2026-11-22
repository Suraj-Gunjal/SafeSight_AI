package com.safesight.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public class ZoneManager {
    private static final String PREFERENCES = "safesight_zones";
    private final SharedPreferences preferences;
    private final Map<ZoneType, SafetyZone> zones = new EnumMap<>(ZoneType.class);

    public ZoneManager(Context context) {
        preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        load();
    }

    public void setZone(ZoneType type, RectF normalizedBounds) {
        RectF bounds = new RectF(
                clamp(normalizedBounds.left), clamp(normalizedBounds.top),
                clamp(normalizedBounds.right), clamp(normalizedBounds.bottom));
        if (bounds.width() < 0.03f || bounds.height() < 0.03f) return;
        zones.put(type, new SafetyZone(type, bounds));
        preferences.edit().putString(type.name(), serialize(bounds)).apply();
    }

    public List<SafetyZone> getZones() {
        return new ArrayList<>(zones.values());
    }

    public ZoneType findZone(float normalizedX, float normalizedY) {
        ZoneType[] priority = {ZoneType.HAZARD, ZoneType.RESTRICTED, ZoneType.WARNING, ZoneType.SAFE};
        for (ZoneType type : priority) {
            SafetyZone zone = zones.get(type);
            if (zone != null && zone.contains(normalizedX, normalizedY)) return type;
        }
        return null;
    }

    public SafetyZone getZone(ZoneType type) {
        return zones.get(type);
    }

    public int getDwellThresholdSeconds(ZoneType type) {
        int defaultValue = type == ZoneType.WARNING ? 5 : type == ZoneType.RESTRICTED ? 3 : type == ZoneType.HAZARD ? 2 : 0;
        return preferences.getInt(type.name() + "_dwell", defaultValue);
    }

    public void setDwellThresholdSeconds(ZoneType type, int seconds) {
        preferences.edit().putInt(type.name() + "_dwell", Math.max(0, seconds)).apply();
    }

    private void load() {
        for (ZoneType type : ZoneType.values()) {
            String stored = preferences.getString(type.name(), null);
            if (stored == null) continue;
            String[] values = stored.split(",");
            if (values.length != 4) continue;
            try {
                zones.put(type, new SafetyZone(type, new RectF(
                        Float.parseFloat(values[0]), Float.parseFloat(values[1]),
                        Float.parseFloat(values[2]), Float.parseFloat(values[3]))));
            } catch (NumberFormatException ignored) {
            }
        }
    }

    private String serialize(RectF bounds) {
        return bounds.left + "," + bounds.top + "," + bounds.right + "," + bounds.bottom;
    }

    private float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
