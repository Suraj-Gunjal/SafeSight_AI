package com.safesight.ai;

import android.Manifest;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.RectF;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Build;
import android.os.SystemClock;
import android.view.Surface;
import android.widget.Button;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.android.gms.tasks.Task;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.objects.DetectedObject;
import com.google.mlkit.vision.objects.ObjectDetection;
import com.google.mlkit.vision.objects.ObjectDetector;
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.io.File;
import java.io.FileOutputStream;

@ExperimentalGetImage
public class MainActivity extends AppCompatActivity {
    private PreviewView previewView;
    private DetectionOverlay detectionOverlay;
    private TextView statusText;
    private TextView metricsText;
    private TextView zoneInstructionText;
    private TextView riskText;
    private TextView inferenceText;
    private TextView performanceText;
    private ExecutorService cameraExecutor;
    private ObjectDetector objectDetector;
    private long fpsWindowStarted;
    private int completedInferences;
    private ZoneManager zoneManager;
    private TrackingManager trackingManager;
    private RiskEngine riskEngine;
    private VerificationManager verificationManager;
    private AdaptiveInferenceController inferenceController;
    private AlertNotifier alertNotifier;
    private int lastInferenceFps;
    private PerformanceMonitor performanceMonitor;
    private EventStore eventStore;
    private ExecutorService snapshotExecutor;
    private ProcessCameraProvider cameraProvider;
    private int[] previousHazardSamples;
    private long lastMotionAlertAt;

    private final ActivityResultLauncher<String> cameraPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) startCamera();
                else statusText.setText("AI: CAMERA PERMISSION REQUIRED");
            });

    private final ActivityResultLauncher<String> notificationPermission = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(), granted -> {
                if (!granted) statusText.setText("AI: ACTIVE (ALERT PERMISSION OFF)");
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        previewView = findViewById(R.id.previewView);
        detectionOverlay = findViewById(R.id.detectionOverlay);
        statusText = findViewById(R.id.statusText);
        metricsText = findViewById(R.id.metricsText);
        zoneInstructionText = findViewById(R.id.zoneInstructionText);
        riskText = findViewById(R.id.riskText);
        inferenceText = findViewById(R.id.inferenceText);
        performanceText = findViewById(R.id.performanceText);
        zoneManager = new ZoneManager(this);
        trackingManager = new TrackingManager();
        riskEngine = new RiskEngine(this);
        verificationManager = new VerificationManager();
        inferenceController = new AdaptiveInferenceController();
        alertNotifier = new AlertNotifier(this);
        performanceMonitor = new PerformanceMonitor();
        eventStore = new EventStore(this);
        snapshotExecutor = Executors.newSingleThreadExecutor();
        findViewById(R.id.eventHistoryButton).setOnClickListener(view -> startActivity(new Intent(this, EventHistoryActivity.class)));
        LocalAlertServer.getInstance(this).start();
        findViewById(R.id.alertAccessButton).setOnClickListener(view -> startActivity(new Intent(this, AlertAccessActivity.class)));
        configureZoneButton(findViewById(R.id.safeButton), ZoneType.SAFE);
        configureZoneButton(findViewById(R.id.warningButton), ZoneType.WARNING);
        configureZoneButton(findViewById(R.id.restrictedButton), ZoneType.RESTRICTED);
        configureZoneButton(findViewById(R.id.hazardButton), ZoneType.HAZARD);
        cameraExecutor = Executors.newSingleThreadExecutor();
        try {
                objectDetector = ObjectDetection.getClient(new ObjectDetectorOptions.Builder()
                    .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
                    .enableMultipleObjects()
                    .enableClassification()
                    .build());
        } catch (Exception exception) {
            statusText.setText("AI: MODEL UNAVAILABLE");
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS);
        }
    }

    private void configureZoneButton(Button button, ZoneType type) {
        button.setOnClickListener(view -> {
            detectionOverlay.setZoneDrawing(type, (zoneType, bounds) -> {
                zoneManager.setZone(zoneType, bounds);
                detectionOverlay.updateZones(zoneManager.getZones());
                zoneInstructionText.setText(zoneType.displayName + " zone saved. Select a zone to edit it.");
            });
            zoneInstructionText.setText("Drawing " + type.displayName + ": drag on the camera preview.");
        });
    }

    @ExperimentalGetImage
    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> providerFuture = ProcessCameraProvider.getInstance(this);
        providerFuture.addListener(() -> {
            try {
                ProcessCameraProvider provider = providerFuture.get();
                cameraProvider = provider;
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build();
                analysis.setAnalyzer(cameraExecutor, this::analyzeImage);
                provider.unbindAll();
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis);
                statusText.setText("AI: ACTIVE");
            } catch (Exception exception) {
                statusText.setText("AI: CAMERA UNAVAILABLE");
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @ExperimentalGetImage
    private void analyzeImage(@NonNull ImageProxy imageProxy) {
        if (!inferenceController.tryAcquire(SystemClock.elapsedRealtime())) {
            performanceMonitor.recordSkippedFrame();
            imageProxy.close();
            return;
        }
        if (objectDetector == null || imageProxy.getImage() == null) {
            imageProxy.close();
            return;
        }
        InputImage image = InputImage.fromMediaImage(imageProxy.getImage(), imageProxy.getImageInfo().getRotationDegrees());
        int width = imageProxy.getWidth();
        int height = imageProxy.getHeight();
        if (imageProxy.getImageInfo().getRotationDegrees() == Surface.ROTATION_90
                || imageProxy.getImageInfo().getRotationDegrees() == Surface.ROTATION_270) {
            width = imageProxy.getHeight();
            height = imageProxy.getWidth();
        }
        final int displayWidth = width;
        final int displayHeight = height;
        long inferenceStartedAt = SystemClock.elapsedRealtime();
        Task<List<DetectedObject>> task = objectDetector.process(image);
        task.addOnSuccessListener(objects -> {
                    performanceMonitor.recordInference(SystemClock.elapsedRealtime() - inferenceStartedAt);
                    showDetectedObjects(objects, displayWidth, displayHeight);
                })
                .addOnFailureListener(error -> runOnUiThread(() -> {
                    statusText.setText("AI: DETECTOR ERROR");
                    metricsText.setText("Camera active; detector error");
                }))
                .addOnCompleteListener(result -> imageProxy.close());
    }

    private void showDetectedObjects(List<DetectedObject> objects, int width, int height) {
        List<DetectedObjectInfo> values = new ArrayList<>();
        for (DetectedObject object : objects) {
            String label = "";
            Float confidence = null;
            if (!object.getLabels().isEmpty()) {
                DetectedObject.Label firstLabel = object.getLabels().get(0);
                label = firstLabel.getText();
                confidence = firstLabel.getConfidence();
            }
            values.add(new DetectedObjectInfo(new android.graphics.RectF(object.getBoundingBox()),
                    object.getTrackingId(), label, confidence));
        }
        showResults(values, width, height);
    }

    private void showResults(List<DetectedObjectInfo> values, int width, int height) {
        long now = SystemClock.elapsedRealtime();
        if (fpsWindowStarted == 0) fpsWindowStarted = now;
        completedInferences++;
        long elapsed = now - fpsWindowStarted;
        int fps = elapsed >= 1000 ? Math.round(completedInferences * 1000f / elapsed) : lastInferenceFps;
        if (elapsed >= 1000) {
            lastInferenceFps = fps;
            fpsWindowStarted = now;
            completedInferences = 0;
        }
        List<TrackedObject> tracks = trackingManager.update(values, width, height, zoneManager, now);
        RiskResult highestRisk = new RiskResult(0, RiskLevel.LOW, new ArrayList<>());
        for (TrackedObject track : tracks) {
            RiskResult risk = riskEngine.calculate(track, width, height, zoneManager, now);
            track.riskScore = risk.score;
            track.riskLevel = risk.level;
            if (risk.score >= highestRisk.score) highestRisk = risk;
            if (verificationManager.evaluate(track, risk, riskEngine.getVerificationThreshold(), now)) {
                if (canSendNotifications()) alertNotifier.notifyVerified(track, risk, now);
                saveVerifiedEvent(track, risk, now);
            }
        }
        inferenceController.update(tracks);
        performanceMonitor.sampleProcessLoad();
        RiskResult displayedRisk = highestRisk;
        runOnUiThread(() -> {
            detectionOverlay.update(tracks, zoneManager.getZones(), width, height);
            Bitmap previewFrame = previewView.getBitmap();
            if (previewFrame != null) {
                LocalAlertServer.getInstance(this).publishFrame(previewFrame);
                detectHazardMotion(previewFrame);
            }
            metricsText.setText("Objects: " + values.size() + "   Tracked: " + tracks.size() + "   FPS: " + lastInferenceFps);
            statusText.setText(values.isEmpty() ? "AI: ACTIVE (NO OBJECTS)" : "AI: ACTIVE");
            riskText.setText("Risk: " + displayedRisk.level + " (" + displayedRisk.score + ")");
            inferenceText.setText("Inference: " + inferenceController.getMode() + " · " + lastInferenceFps + " FPS");
            performanceText.setText("Latency: " + performanceMonitor.averageLatencyMs() + " ms · Skipped: " + performanceMonitor.skippedFrames()
                    + " · CPU: " + performanceMonitor.cpuPercent() + "% · Heap: " + performanceMonitor.heapUsedMb() + " MB");
        });
    }

    private void detectHazardMotion(Bitmap frame) {
        SafetyZone hazard = zoneManager.getZone(ZoneType.HAZARD);
        if (hazard == null || frame.getWidth() < 8 || frame.getHeight() < 8) return;
        RectF bounds = hazard.bounds;
        int[] samples = new int[64];
        int changed = 0;
        int sampleIndex = 0;
        for (int row = 0; row < 8; row++) {
            int y = Math.min(frame.getHeight() - 1,
                    Math.max(0, (int) ((bounds.top + (row + 0.5f) / 8f * bounds.height()) * frame.getHeight())));
            for (int column = 0; column < 8; column++) {
                int x = Math.min(frame.getWidth() - 1,
                        Math.max(0, (int) ((bounds.left + (column + 0.5f) / 8f * bounds.width()) * frame.getWidth())));
                int pixel = frame.getPixel(x, y);
                samples[sampleIndex] = ((pixel >> 16 & 0xFF) * 30
                        + (pixel >> 8 & 0xFF) * 59 + (pixel & 0xFF) * 11) / 100;
                if (previousHazardSamples != null
                        && Math.abs(samples[sampleIndex] - previousHazardSamples[sampleIndex]) >= 22) {
                    changed++;
                }
                sampleIndex++;
            }
        }
        previousHazardSamples = samples;
        if (changed >= 10 && SystemClock.elapsedRealtime() - lastMotionAlertAt >= 5000L) {
            lastMotionAlertAt = SystemClock.elapsedRealtime();
            LocalAlertServer.getInstance(this).publishMotionAlert(
                    Math.min(100, 50 + changed), "HAZARD", "Movement detected inside the HAZARD zone");
        }
    }

    private void saveVerifiedEvent(TrackedObject track, RiskResult risk, long timestamp) {
        Bitmap snapshot = previewView.getBitmap();
        String zone = track.zone == null ? "Outside zones" : track.zone.displayName;
        long dwell = track.zoneEnteredAt == 0 ? 0L : (timestamp - track.zoneEnteredAt) / 1000L;
        String reason = risk.reasons.isEmpty() ? "Verified context" : android.text.TextUtils.join(", ", risk.reasons);
        EventRecord record = new EventRecord(System.currentTimeMillis(), risk.level.name(), risk.score, zone, track.id,
                dwell, track.movement, reason, null);
        LocalAlertServer.getInstance(this).publish(record);
        snapshotExecutor.execute(() -> {
            String path = writeSnapshot(snapshot, timestamp);
            eventStore.add(new EventRecord(record.timestamp, record.riskLevel, record.riskScore, record.zone, record.objectId,
                    record.dwellSeconds, record.direction, record.reason, path));
            for (String removedPath : eventStore.pruneAndGetRemovedSnapshots()) {
                new File(removedPath).delete();
            }
        });
    }

    private String writeSnapshot(Bitmap bitmap, long timestamp) {
        if (bitmap == null) return null;
        File directory = new File(getFilesDir(), "snapshots");
        if (!directory.exists() && !directory.mkdirs()) return null;
        File output = new File(directory, "event_" + timestamp + ".jpg");
        try (FileOutputStream stream = new FileOutputStream(output)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 70, stream);
            bitmap.recycle();
            return output.getAbsolutePath();
        } catch (Exception ignored) {
            if (!bitmap.isRecycled()) bitmap.recycle();
            return null;
        }
    }

    private boolean canSendNotifications() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (objectDetector != null) objectDetector.close();
        if (cameraExecutor != null) cameraExecutor.shutdown();
        if (snapshotExecutor != null) snapshotExecutor.shutdown();
        if (cameraProvider != null) cameraProvider.unbindAll();
    }
}
