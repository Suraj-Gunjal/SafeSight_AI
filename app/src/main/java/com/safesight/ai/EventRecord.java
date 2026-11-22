package com.safesight.ai;

public class EventRecord {
    public final long timestamp;
    public final String riskLevel;
    public final int riskScore;
    public final String zone;
    public final int objectId;
    public final long dwellSeconds;
    public final String direction;
    public final String reason;
    public final String snapshotPath;

    public EventRecord(long timestamp, String riskLevel, int riskScore, String zone, int objectId,
                       long dwellSeconds, String direction, String reason, String snapshotPath) {
        this.timestamp = timestamp;
        this.riskLevel = riskLevel;
        this.riskScore = riskScore;
        this.zone = zone;
        this.objectId = objectId;
        this.dwellSeconds = dwellSeconds;
        this.direction = direction;
        this.reason = reason;
        this.snapshotPath = snapshotPath;
    }
}
