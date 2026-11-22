package com.safesight.ai;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class AlertNotifier {
    private static final String CHANNEL_ID = "safesight_alerts";
    private final Context context;
    private int nextNotificationId = 100;

    public AlertNotifier(Context context) {
        this.context = context;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, "SafeSight Alerts", NotificationManager.IMPORTANCE_HIGH);
            context.getSystemService(NotificationManager.class).createNotificationChannel(channel);
        }
    }

    public void notifyVerified(TrackedObject track, RiskResult risk, long now) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        String zone = track.zone == null ? "Outside zones" : track.zone.displayName;
        long dwell = track.zoneEnteredAt == 0 ? 0 : (now - track.zoneEnteredAt) / 1000L;
        String reasons = risk.reasons.isEmpty() ? "Verified context" : android.text.TextUtils.join(", ", risk.reasons);
        String detail = new SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(new Date())
                + " | " + zone + " | ID " + track.id + " | " + dwell + "s | " + track.movement + " | " + reasons;
        NotificationCompat.Builder notification = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("SafeSight " + risk.level + " — " + risk.score + "/100")
                .setContentText(zone + " | Object " + track.id)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(detail))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true);
        NotificationManagerCompat.from(context).notify(nextNotificationId++, notification.build());
    }
}
