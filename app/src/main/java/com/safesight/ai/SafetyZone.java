package com.safesight.ai;

import android.graphics.RectF;

public class SafetyZone {
    public final ZoneType type;
    public final RectF bounds;

    public SafetyZone(ZoneType type, RectF bounds) {
        this.type = type;
        this.bounds = bounds;
    }

    public boolean contains(float x, float y) {
        return bounds.contains(x, y);
    }
}
