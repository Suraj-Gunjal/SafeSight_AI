package com.safesight.ai;

public enum ZoneType {
    SAFE("SAFE", 0x5500C853),
    WARNING("WARNING", 0x55FFD600),
    RESTRICTED("RESTRICTED", 0x55FF6D00),
    HAZARD("HAZARD", 0x55D50000);

    public final String displayName;
    public final int color;

    ZoneType(String displayName, int color) {
        this.displayName = displayName;
        this.color = color;
    }
}
