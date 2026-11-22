package com.safesight.ai;

import android.os.Process;

public class PerformanceMonitor {
    private long totalLatencyMs;
    private int completedFrames;
    private int skippedFrames;
    private long lastCpuTime;
    private long lastWallTime;
    private int cpuPercent;

    public synchronized void recordInference(long latencyMs) {
        totalLatencyMs += latencyMs;
        completedFrames++;
    }

    public synchronized void recordSkippedFrame() {
        skippedFrames++;
    }

    public synchronized int averageLatencyMs() {
        return completedFrames == 0 ? 0 : (int) (totalLatencyMs / completedFrames);
    }

    public synchronized int skippedFrames() {
        return skippedFrames;
    }

    public synchronized void sampleProcessLoad() {
        long wall = android.os.SystemClock.elapsedRealtime();
        long cpu = Process.getElapsedCpuTime();
        if (lastWallTime != 0 && wall > lastWallTime) {
            long cpuMillis = cpu - lastCpuTime;
            cpuPercent = (int) Math.max(0, Math.min(100, cpuMillis * 100L / (wall - lastWallTime)));
        }
        lastWallTime = wall;
        lastCpuTime = cpu;
    }

    public synchronized int cpuPercent() {
        return cpuPercent;
    }

    public int heapUsedMb() {
        Runtime runtime = Runtime.getRuntime();
        return (int) ((runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L));
    }
}
