package com.example.airpodsforandroid;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;

public class NotificationHelper {
    public static final String CHANNEL_ID = "airpods_status";
    private static final int NOTIFICATION_ID = 1001;

    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager.getNotificationChannel(CHANNEL_ID) != null) {
                return;
            }
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "AirPods Status",
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Persistent AirPods battery and connection status");
            manager.createNotificationChannel(channel);
        }
    }

    public static Notification buildForegroundNotification(Context context, BatteryData data) {
        ensureChannel(context);
        Intent intent = new Intent(context, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
                context,
                0,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        String title = data.connected ? "Connected" : "Disconnected";
        String content = buildContentText(data);

        return new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_airpods)
                .setContentTitle(title)
                .setContentText(content)
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    public static void updateNotification(Context context, BatteryData data) {
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        manager.notify(NOTIFICATION_ID, buildForegroundNotification(context, data));
    }

    public static int getNotificationId() {
        return NOTIFICATION_ID;
    }

    private static String buildContentText(BatteryData data) {
        if (data.overall >= 0) {
            return "Battery " + data.overall + "%";
        }
        return "L " + data.formatLevel(data.left)
                + "  R " + data.formatLevel(data.right)
                + "  Case " + data.formatLevel(data.caseLevel);
    }
}
