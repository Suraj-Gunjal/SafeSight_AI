package com.safesight.ai;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PointF;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import java.util.Collections;
import java.util.List;

public class DetectionOverlay extends View {
    public interface ZoneDrawListener {
        void onZoneDrawn(ZoneType type, RectF normalizedBounds);
    }

    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint zonePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trajectoryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private List<TrackedObject> tracks = Collections.emptyList();
    private List<SafetyZone> zones = Collections.emptyList();
    private int imageWidth;
    private int imageHeight;
    private ZoneType drawingZoneType;
    private ZoneDrawListener zoneDrawListener;
    private PointF drawStart;
    private PointF drawEnd;

    public DetectionOverlay(Context context, AttributeSet attrs) {
        super(context, attrs);
        setClickable(true);
        boxPaint.setColor(Color.rgb(0, 230, 118));
        boxPaint.setStyle(Paint.Style.STROKE);
        boxPaint.setStrokeWidth(4f);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(26f);
        textPaint.setStyle(Paint.Style.FILL);
        trajectoryPaint.setColor(Color.rgb(3, 169, 244));
        trajectoryPaint.setStyle(Paint.Style.STROKE);
        trajectoryPaint.setStrokeWidth(5f);
    }

    public void update(List<TrackedObject> values, List<SafetyZone> zoneValues, int width, int height) {
        tracks = values;
        zones = zoneValues;
        imageWidth = width;
        imageHeight = height;
        invalidate();
    }

    public void updateZones(List<SafetyZone> zoneValues) {
        zones = zoneValues;
        if (imageWidth == 0 || imageHeight == 0) {
            imageWidth = getWidth();
            imageHeight = getHeight();
        }
        invalidate();
    }

    public void setZoneDrawing(ZoneType type, ZoneDrawListener listener) {
        drawingZoneType = type;
        zoneDrawListener = listener;
        drawStart = null;
        drawEnd = null;
        invalidate();
    }

    public void stopZoneDrawing() {
        drawingZoneType = null;
        drawStart = null;
        drawEnd = null;
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (drawingZoneType == null) return false;
        if (imageWidth == 0 || imageHeight == 0) {
            imageWidth = getWidth();
            imageHeight = getHeight();
        }
        PointF point = viewToNormalized(event.getX(), event.getY());
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            drawStart = point;
            drawEnd = point;
            invalidate();
            return true;
        }
        if (event.getAction() == MotionEvent.ACTION_MOVE) {
            drawEnd = point;
            invalidate();
            return true;
        }
        if (event.getAction() == MotionEvent.ACTION_UP) {
            drawEnd = point;
            RectF bounds = orderedBounds(drawStart, drawEnd);
            if (zoneDrawListener != null) zoneDrawListener.onZoneDrawn(drawingZoneType, bounds);
            stopZoneDrawing();
            return true;
        }
        if (event.getAction() == MotionEvent.ACTION_CANCEL) {
            stopZoneDrawing();
            return true;
        }
        return true;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (imageWidth == 0 || imageHeight == 0) return;
        for (SafetyZone zone : zones) drawZone(canvas, zone.type, zone.bounds);
        if (drawingZoneType != null && drawStart != null && drawEnd != null) {
            drawZone(canvas, drawingZoneType, orderedBounds(drawStart, drawEnd));
        }
        for (TrackedObject track : tracks) drawTrack(canvas, track);
    }

    private void drawZone(Canvas canvas, ZoneType type, RectF normalizedBounds) {
        RectF box = normalizedToView(normalizedBounds);
        zonePaint.setColor(type.color);
        zonePaint.setStyle(Paint.Style.FILL);
        canvas.drawRect(box, zonePaint);
        zonePaint.setColor(type.color | 0xFF000000);
        zonePaint.setStyle(Paint.Style.STROKE);
        zonePaint.setStrokeWidth(4f);
        canvas.drawRect(box, zonePaint);
        textPaint.setColor(type.color | 0xFF000000);
        canvas.drawText(type.displayName, box.left + 8f, box.top + 28f, textPaint);
        textPaint.setColor(Color.WHITE);
    }

    private void drawTrack(Canvas canvas, TrackedObject track) {
        List<PointF> points = track.getPositions();
        if (points.size() > 1) {
            Path path = new Path();
            PointF first = sourceToView(points.get(0));
            path.moveTo(first.x, first.y);
            for (int i = 1; i < points.size(); i++) {
                PointF point = sourceToView(points.get(i));
                path.lineTo(point.x, point.y);
            }
            canvas.drawPath(path, trajectoryPaint);
        }
        RectF source = track.boundingBox;
        RectF box = sourceToView(source);
        canvas.drawRect(box, boxPaint);
        String label = "ID " + track.id;
        if (track.label != null && !track.label.isEmpty()) label += " " + track.label;
        if (track.confidence != null) label += " " + Math.round(track.confidence * 100f) + "%";
        canvas.drawText(label, box.left, Math.max(28f, box.top - 36f), textPaint);
        String context = (track.zone == null ? "OUTSIDE" : track.zone.displayName)
                + "  " + dwellText(track) + "  " + track.movement;
        canvas.drawText(context, box.left, Math.max(56f, box.top - 8f), textPaint);
        canvas.drawText("RISK " + track.riskScore + " " + track.riskLevel + " " + track.verificationState,
                box.left, Math.max(84f, box.top + 22f), textPaint);
    }

    private String dwellText(TrackedObject track) {
        if (track.zoneEnteredAt == 0) return "0s";
        return ((android.os.SystemClock.elapsedRealtime() - track.zoneEnteredAt) / 1000L) + "s";
    }

    private RectF sourceToView(RectF source) {
        float scale = scale();
        float offsetX = (getWidth() - imageWidth * scale) / 2f;
        float offsetY = (getHeight() - imageHeight * scale) / 2f;
        return new RectF(source.left * scale + offsetX, source.top * scale + offsetY,
                source.right * scale + offsetX, source.bottom * scale + offsetY);
    }

    private PointF sourceToView(PointF source) {
        float scale = scale();
        return new PointF(source.x * scale + (getWidth() - imageWidth * scale) / 2f,
                source.y * scale + (getHeight() - imageHeight * scale) / 2f);
    }

    private RectF normalizedToView(RectF normalized) {
        return sourceToView(new RectF(normalized.left * imageWidth, normalized.top * imageHeight,
                normalized.right * imageWidth, normalized.bottom * imageHeight));
    }

    private PointF viewToNormalized(float viewX, float viewY) {
        float scale = scale();
        float x = (viewX - (getWidth() - imageWidth * scale) / 2f) / (imageWidth * scale);
        float y = (viewY - (getHeight() - imageHeight * scale) / 2f) / (imageHeight * scale);
        return new PointF(clamp(x), clamp(y));
    }

    private RectF orderedBounds(PointF a, PointF b) {
        return new RectF(Math.min(a.x, b.x), Math.min(a.y, b.y), Math.max(a.x, b.x), Math.max(a.y, b.y));
    }

    private float scale() {
        return Math.max((float) getWidth() / imageWidth, (float) getHeight() / imageHeight);
    }

    private float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }
}
