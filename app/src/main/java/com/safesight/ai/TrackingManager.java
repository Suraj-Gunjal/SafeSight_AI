package com.safesight.ai;

import android.graphics.PointF;
import android.graphics.RectF;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class TrackingManager {
    private static final long LOST_TRACK_TIMEOUT_MS = 2500L;
    private final Map<Integer, TrackedObject> tracks = new HashMap<>();
    private int nextSyntheticId = -1;

    public List<TrackedObject> update(List<DetectedObjectInfo> detections, int imageWidth, int imageHeight,
                                      ZoneManager zoneManager, long timestamp) {
        for (DetectedObjectInfo detection : detections) {
            int id = detection.trackingId == null ? findMatchingId(detection.boundingBox, timestamp) : detection.trackingId;
            if (id == 0) id = nextSyntheticId--;
            TrackedObject track = tracks.get(id);
            if (track == null) {
                track = new TrackedObject(id, detection.boundingBox, detection.label, detection.confidence, timestamp);
                tracks.put(id, track);
            } else {
                track.update(detection.boundingBox, detection.label, detection.confidence, timestamp);
            }
            updateContext(track, imageWidth, imageHeight, zoneManager, timestamp);
        }
        Iterator<Map.Entry<Integer, TrackedObject>> iterator = tracks.entrySet().iterator();
        while (iterator.hasNext()) {
            if (timestamp - iterator.next().getValue().lastSeenAt > LOST_TRACK_TIMEOUT_MS) iterator.remove();
        }
        return new ArrayList<>(tracks.values());
    }

    private int findMatchingId(RectF box, long timestamp) {
        float bestOverlap = 0.3f;
        int result = 0;
        for (TrackedObject track : tracks.values()) {
            if (timestamp - track.lastSeenAt > LOST_TRACK_TIMEOUT_MS) continue;
            RectF intersection = new RectF(track.boundingBox);
            if (!intersection.intersect(box)) continue;
            float overlap = intersection.width() * intersection.height()
                    / (track.boundingBox.width() * track.boundingBox.height() + box.width() * box.height()
                    - intersection.width() * intersection.height());
            if (overlap > bestOverlap) {
                bestOverlap = overlap;
                result = track.id;
            }
        }
        return result;
    }

    private void updateContext(TrackedObject track, int imageWidth, int imageHeight, ZoneManager zoneManager, long now) {
        PointF latest = track.getLatestPosition();
        if (latest == null) return;
        float x = latest.x / imageWidth;
        float y = latest.y / imageHeight;
        ZoneType newZone = zoneManager.findZone(x, y);
        if (newZone != track.zone) {
            track.zone = newZone;
            track.zoneEnteredAt = newZone == null ? 0L : now;
        }
        PointF earlier = track.getEarlierPosition();
        if (earlier == null) return;
        float moved = distance(latest, earlier) / Math.max(imageWidth, imageHeight);
        if (moved < 0.015f) {
            track.movement = "STATIONARY";
            return;
        }
        ZoneType directionTarget = nearestApproachedZone(earlier, latest, imageWidth, imageHeight, zoneManager);
        if (directionTarget == ZoneType.HAZARD) track.movement = "TOWARD HAZARD";
        else if (directionTarget != null) track.movement = "TOWARD " + directionTarget.displayName;
        else track.movement = "MOVING";
    }

    private ZoneType nearestApproachedZone(PointF earlier, PointF latest, int width, int height, ZoneManager manager) {
        ZoneType best = null;
        float greatestImprovement = 0.02f;
        for (SafetyZone zone : manager.getZones()) {
            float before = distanceToZone(earlier, zone.bounds, width, height);
            float after = distanceToZone(latest, zone.bounds, width, height);
            float improvement = before - after;
            if (improvement > greatestImprovement) {
                greatestImprovement = improvement;
                best = zone.type;
            }
        }
        return best;
    }

    private float distanceToZone(PointF point, RectF normalized, int width, int height) {
        float x = point.x / width;
        float y = point.y / height;
        float dx = Math.max(normalized.left - x, Math.max(0f, x - normalized.right));
        float dy = Math.max(normalized.top - y, Math.max(0f, y - normalized.bottom));
        return (float) Math.sqrt(dx * dx + dy * dy);
    }

    private float distance(PointF a, PointF b) {
        float x = a.x - b.x;
        float y = a.y - b.y;
        return (float) Math.sqrt(x * x + y * y);
    }
}
