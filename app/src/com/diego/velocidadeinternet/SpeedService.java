package com.diego.velocidadeinternet;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Icon;
import android.net.TrafficStats;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Serviço em primeiro plano que lê os contadores de tráfego do sistema
 * (TrafficStats) a cada segundo e mostra download/upload na notificação,
 * com a velocidade também desenhada no ícone da barra de status.
 *
 * Sem permissão de INTERNET: só lê contadores locais, nada sai do aparelho.
 * Uso do dia/mês é acumulado localmente a partir das diferenças dos
 * contadores (sem permissão pesada de estatísticas de uso).
 */
public class SpeedService extends Service {
    static final String ACTION_STOP = "com.diego.velocidadeinternet.STOP";
    private static final String CHANNEL = "velocidade";
    private static final int NOTIF_ID = 1;
    private static final int HISTORY = 60;

    // Estado compartilhado com a tela principal (mesmo processo).
    static volatile boolean running = false;
    static volatile double downBps = 0, upBps = 0;
    static volatile double peakDown = 0, peakUp = 0;
    static volatile long todayRx = 0, todayTx = 0, monthRx = 0, monthTx = 0;
    static final double[] histDown = new double[HISTORY];
    static final double[] histUp = new double[HISTORY];
    static volatile int histPos = 0; // próxima posição a escrever

    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private long lastRx = -1, lastTx = -1, lastTime = 0;
    private int ticks = 0;

    private final Runnable loop = new Runnable() {
        @Override public void run() {
            sample();
            handler.postDelayed(this, 1000);
        }
    };

    static void start(Context ctx) {
        Intent i = new Intent(ctx, SpeedService.class);
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
        else ctx.startService(i);
    }

    static void stop(Context ctx) {
        ctx.stopService(new Intent(ctx, SpeedService.class));
    }

    @Override public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("uso", MODE_PRIVATE);
        loadUsage();
        createChannel();
        Notification n = buildNotification();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(NOTIF_ID, n);
        }
        running = true;
        lastRx = TrafficStats.getTotalRxBytes();
        lastTx = TrafficStats.getTotalTxBytes();
        lastTime = SystemClock.elapsedRealtime();
        // Tráfego desde a última leitura entra no uso do dia/mês.
        accumulateFromLastReading();
        handler.postDelayed(loop, 1000);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            prefs.edit().putBoolean("enabled", false).apply();
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(loop);
        saveUsage();
        running = false;
        downBps = 0; upBps = 0;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    private void sample() {
        long rx = TrafficStats.getTotalRxBytes();
        long tx = TrafficStats.getTotalTxBytes();
        long now = SystemClock.elapsedRealtime();
        if (rx == TrafficStats.UNSUPPORTED || tx == TrafficStats.UNSUPPORTED) return;
        double secs = Math.max(0.1, (now - lastTime) / 1000.0);
        long dRx = delta(rx, lastRx), dTx = delta(tx, lastTx);
        lastRx = rx; lastTx = tx; lastTime = now;

        // Suavização leve para o número não pular tanto.
        downBps = downBps * 0.4 + (dRx / secs) * 0.6;
        upBps = upBps * 0.4 + (dTx / secs) * 0.6;
        if (downBps > peakDown) peakDown = downBps;
        if (upBps > peakUp) peakUp = upBps;

        synchronized (histDown) {
            histDown[histPos] = downBps;
            histUp[histPos] = upBps;
            histPos = (histPos + 1) % HISTORY;
        }

        rolloverIfNeeded();
        todayRx += dRx; todayTx += dTx;
        monthRx += dRx; monthTx += dTx;
        if (++ticks % 10 == 0) saveUsage();

        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) nm.notify(NOTIF_ID, buildNotification());
    }

    /** Diferença de contador; se reiniciou (aparelho religado), conta desde o boot. */
    private static long delta(long current, long previous) {
        if (previous < 0) return 0;
        return current >= previous ? current - previous : current;
    }

    // ---- Uso do dia / mês (acumulado local) ----

    private String dayKey() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    private String monthKey() {
        return new SimpleDateFormat("yyyy-MM", Locale.US).format(new Date());
    }

    private void loadUsage() {
        todayRx = prefs.getLong("todayRx", 0);
        todayTx = prefs.getLong("todayTx", 0);
        monthRx = prefs.getLong("monthRx", 0);
        monthTx = prefs.getLong("monthTx", 0);
        rolloverIfNeeded();
    }

    private void rolloverIfNeeded() {
        String today = dayKey(), month = monthKey();
        if (!today.equals(prefs.getString("dayKey", ""))) {
            todayRx = 0; todayTx = 0;
            prefs.edit().putString("dayKey", today).apply();
        }
        if (!month.equals(prefs.getString("monthKey", ""))) {
            monthRx = 0; monthTx = 0;
            prefs.edit().putString("monthKey", month).apply();
        }
    }

    private void accumulateFromLastReading() {
        long prevRx = prefs.getLong("lastRx", -1);
        long prevTx = prefs.getLong("lastTx", -1);
        if (prevRx >= 0 && lastRx >= 0) {
            long dRx = delta(lastRx, prevRx), dTx = delta(lastTx, prevTx);
            // Só soma se a última leitura foi hoje (senão mistura dias).
            if (dayKey().equals(prefs.getString("dayKey", ""))) {
                todayRx += dRx; todayTx += dTx;
            }
            if (monthKey().equals(prefs.getString("monthKey", ""))) {
                monthRx += dRx; monthTx += dTx;
            }
        }
        saveUsage();
    }

    private void saveUsage() {
        if (prefs == null) return;
        prefs.edit()
                .putLong("todayRx", todayRx).putLong("todayTx", todayTx)
                .putLong("monthRx", monthRx).putLong("monthTx", monthTx)
                .putLong("lastRx", lastRx).putLong("lastTx", lastTx)
                .putString("dayKey", dayKey()).putString("monthKey", monthKey())
                .apply();
    }

    // ---- Notificação ----

    private void createChannel() {
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null || nm.getNotificationChannel(CHANNEL) != null) return;
        NotificationChannel ch = new NotificationChannel(
                CHANNEL, "Velocidade em tempo real", NotificationManager.IMPORTANCE_LOW);
        ch.setDescription("Download e upload atuais na barra de status");
        ch.setShowBadge(false);
        nm.createNotificationChannel(ch);
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, SpeedService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        String title = "↓ " + Fmt.speed(downBps) + "   ↑ " + Fmt.speed(upBps);
        String text = "Hoje: ↓ " + Fmt.volume(todayRx) + "  ↑ " + Fmt.volume(todayTx);

        return new Notification.Builder(this, CHANNEL)
                .setSmallIcon(Icon.createWithBitmap(speedIcon(downBps)))
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(openPi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_SERVICE)
                .addAction(new Notification.Action.Builder(
                        Icon.createWithResource(this, android.R.drawable.ic_media_pause),
                        "Parar", stopPi).build())
                .build();
    }

    /** Ícone da barra de status com a velocidade de download desenhada. */
    private Bitmap speedIcon(double bps) {
        Bitmap bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        String value = Fmt.compact(bps);
        paint.setTextSize(value.length() <= 3 ? 52 : 42);
        canvas.drawText(value, 48, 62, paint);
        return bmp;
    }
}
