package com.safesight.ai;

import android.graphics.PointF;
import android.graphics.RectF;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

public class TrackedObject {
    private static final int MAX_HISTORY_POINTS = 20;
    public final int id;
    public RectF boundingBox;
    public String label;
    public Float confidence;
    public ZoneType zone;
    public long zoneEnteredAt;
    public long lastSeenAt;
    public String movement = "STATIONARY";
    public int riskScore;
    public RiskLevel riskLevel = RiskLevel.LOW;
    public VerificationState verificationState = VerificationState.NORMAL;
    private final ArrayDeque<PointF> positions = new ArrayDeque<>();

    public TrackedObject(int id, RectF boundingBox, String label, Float confidence, long timestamp) {
        this.id = id;
        update(boundingBox, label, confidence, timestamp);
    }

    public void update(RectF box, String newLabel, Float newConfidence, long timestamp) {
        boundingBox = new RectF(box);
        label = newLabel;
        confidence = newConfidence;
        lastSeenAt = timestamp;
        positions.addLast(new PointF(box.centerX(), box.centerY()));
        while (positions.size() > MAX_HISTORY_POINTS) positions.removeFirst();
    }

    public List<PointF> getPositions() {
        return new ArrayList<>(positions);
    }

    public PointF getLatestPosition() {
        return positions.peekLast();
    }

    public PointF getEarlierPosition() {
        if (positions.size() < 5) return positions.peekFirst();
        int target = positions.size() - 5;
        int index = 0;
        for (PointF point : positions) {
            if (index++ == target) return point;
        }
        return positions.peekFirst();
    }
}
