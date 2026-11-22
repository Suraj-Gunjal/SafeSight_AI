package com.safesight.ai;

import android.graphics.RectF;

public class DetectedObjectInfo {
    public final RectF boundingBox;
    public final Integer trackingId;
    public final String label;
    public final Float confidence;

    public DetectedObjectInfo(RectF boundingBox, Integer trackingId, String label, Float confidence) {
        this.boundingBox = boundingBox;
        this.trackingId = trackingId;
        this.label = label;
        this.confidence = confidence;
    }
}
