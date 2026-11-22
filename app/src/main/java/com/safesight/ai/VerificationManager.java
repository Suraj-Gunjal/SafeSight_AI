package com.safesight.ai;

import java.util.HashMap;
import java.util.Map;

public class VerificationManager {
    private static final long OBSERVATION_DELAY_MS = 1000L;
    private static final long EVALUATION_DELAY_MS = 1500L;
    private static final long VERIFICATION_DELAY_MS = 1000L;
    private static final long COOLDOWN_MS = 30000L;
    private final Map<Integer, Session> sessions = new HashMap<>();

    public boolean evaluate(TrackedObject track, RiskResult risk, int threshold, long now) {
        Session session = sessions.get(track.id);
        if (session == null) {
            session = new Session();
            sessions.put(track.id, session);
        }
        if (session.state == VerificationState.COOLDOWN) {
            if (now < session.cooldownUntil) return false;
            session.transition(VerificationState.NORMAL, now);
        }
        if (session.state == VerificationState.ALERTED) {
            session.transition(VerificationState.COOLDOWN, now);
            track.verificationState = session.state;
            return false;
        }
        if (track.zone == null || risk.score < threshold) {
            session.transition(VerificationState.NORMAL, now);
            track.verificationState = session.state;
            return false;
        }
        if (session.state == VerificationState.NORMAL) session.transition(VerificationState.ENTRY, now);
        else if (session.state == VerificationState.ENTRY && now - session.changedAt >= OBSERVATION_DELAY_MS) {
            session.transition(VerificationState.OBSERVATION, now);
        } else if (session.state == VerificationState.OBSERVATION && now - session.changedAt >= EVALUATION_DELAY_MS) {
            session.transition(VerificationState.RISK_EVALUATION, now);
        } else if (session.state == VerificationState.RISK_EVALUATION && now - session.changedAt >= VERIFICATION_DELAY_MS) {
            session.transition(VerificationState.VERIFIED, now);
        }
        if (session.state == VerificationState.VERIFIED) {
            session.transition(VerificationState.ALERTED, now);
            session.cooldownUntil = now + COOLDOWN_MS;
            track.verificationState = session.state;
            return true;
        }
        track.verificationState = session.state;
        return false;
    }

    private static class Session {
        VerificationState state = VerificationState.NORMAL;
        long changedAt;
        long cooldownUntil;

        void transition(VerificationState next, long now) {
            if (state != next) {
                state = next;
                changedAt = now;
            }
        }
    }
}
