package com.safesight.ai;

public enum InferenceMode {
    IDLE(2), ACTIVE(5), HIGH_RISK(9);

    public final int targetFps;

    InferenceMode(int targetFps) {
        this.targetFps = targetFps;
    }
}
