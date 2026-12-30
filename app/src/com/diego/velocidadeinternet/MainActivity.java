package com.diego.velocidadeinternet;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Velocidade da Internet — medidor leve em tempo real.
 * A medição roda no SpeedService (notificação fixa); esta tela só exibe.
 */
public class MainActivity extends Activity {
    static final int BG = 0xFF0F172A, CARD = 0xFF1E293B, TXT = 0xFFF1F5F9,
            MUT = 0xFF94A3B8, ACC = 0xFF4ADE80, BLUE = 0xFF38BDF8;

    private final Runnable refresh = this::updateUi;
    private TextView downView, upView, downMbps, upMbps, peakView, todayView, monthView, statusView;
    private Button toggleBtn;
    private ChartView chart;
    private SharedPreferences prefs;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("uso", MODE_PRIVATE);
        setContentView(buildUi());

        boolean enabled = prefs.getBoolean("enabled", true);
        if (enabled && !SpeedService.running) {
            if (Build.VERSION.SDK_INT >= 33
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                            != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            } else {
                SpeedService.start(this);
            }
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == 1) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                SpeedService.start(this);
            } else {
                Toast.makeText(this,
                        "Sem a permissão, a velocidade não aparece na notificação.",
                        Toast.LENGTH_LONG).show();
                SpeedService.start(this); // mede mesmo assim; notificação fica oculta
            }
        }
    }

    @Override protected void onResume() {
        super.onResume();
        SpeedService.observe(refresh);
        updateUi();
    }

    @Override protected void onPause() {
        SpeedService.removeObserver(refresh);
        super.onPause();
    }

    private void updateUi() {
        boolean running = SpeedService.running;
        downView.setText(Fmt.speed(running ? SpeedService.downBps : 0));
        upView.setText(Fmt.speed(running ? SpeedService.upBps : 0));
        downMbps.setText(Fmt.mbps(running ? SpeedService.downBps : 0));
        upMbps.setText(Fmt.mbps(running ? SpeedService.upBps : 0));
        peakView.setText("Pico da sessão:  ↓ " + Fmt.speed(SpeedService.peakDown)
                + "   ↑ " + Fmt.speed(SpeedService.peakUp));
        todayView.setText("Hoje\n↓ " + Fmt.volume(SpeedService.todayRx)
                + "\n↑ " + Fmt.volume(SpeedService.todayTx));
        monthView.setText("Este mês\n↓ " + Fmt.volume(SpeedService.monthRx)
                + "\n↑ " + Fmt.volume(SpeedService.monthTx));
        statusView.setText(running
                ? "Monitorando — velocidade também na notificação"
                : "Monitoramento parado");
        toggleBtn.setText(running ? "Parar monitoramento" : "Iniciar monitoramento");
        chart.invalidate();
    }

    // ---- Interface (programática, tema escuro igual aos outros apps) ----

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView text(String s, int sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(CARD);
        bg.setCornerRadius(dp(16));
        c.setBackground(bg);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(12);
        c.setLayoutParams(lp);
        return c;
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(16), dp(20), dp(16), dp(20));

        root.addView(text("Velocidade da Internet", 24, TXT, true));
        TextView sub = text("Download e upload em tempo real, sem acessar a rede", 13, MUT, false);
        sub.setPadding(0, dp(4), 0, dp(16));
        root.addView(sub);

        // Download / Upload lado a lado
        LinearLayout speeds = new LinearLayout(this);
        speeds.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout downCard = card();
        downCard.addView(text("↓ DOWNLOAD", 12, ACC, true));
        downView = text("0 B/s", 26, TXT, true);
        downCard.addView(downView);
        downMbps = text("0,0 Mbps", 13, MUT, false);
        downCard.addView(downMbps);
        LinearLayout upCard = card();
        upCard.addView(text("↑ UPLOAD", 12, BLUE, true));
        upView = text("0 B/s", 26, TXT, true);
        upCard.addView(upView);
        upMbps = text("0,0 Mbps", 13, MUT, false);
        upCard.addView(upMbps);
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        half.rightMargin = dp(6);
        downCard.setLayoutParams(half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        half2.leftMargin = dp(6);
        half2.bottomMargin = dp(12);
        upCard.setLayoutParams(half2);
        speeds.addView(downCard);
        speeds.addView(upCard);
        root.addView(speeds);

        // Gráfico dos últimos 60 segundos
        LinearLayout chartCard = card();
        chartCard.addView(text("Últimos 60 segundos", 12, MUT, true));
        chart = new ChartView(this);
        chart.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(160)));
        chartCard.addView(chart);
        peakView = text("Pico da sessão:  ↓ 0 B/s   ↑ 0 B/s", 13, MUT, false);
        chartCard.addView(peakView);
        root.addView(chartCard);

        // Uso do dia / mês
        LinearLayout usage = new LinearLayout(this);
        usage.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout todayCard = card();
        todayView = text("Hoje\n↓ 0 B\n↑ 0 B", 16, TXT, false);
        todayCard.addView(todayView);
        LinearLayout monthCard = card();
        monthView = text("Este mês\n↓ 0 B\n↑ 0 B", 16, TXT, false);
        monthCard.addView(monthView);
        LinearLayout.LayoutParams h1 = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        h1.rightMargin = dp(6);
        todayCard.setLayoutParams(h1);
        LinearLayout.LayoutParams h2 = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        h2.leftMargin = dp(6);
        h2.bottomMargin = dp(12);
        monthCard.setLayoutParams(h2);
        usage.addView(todayCard);
        usage.addView(monthCard);
        root.addView(usage);

        statusView = text("", 13, MUT, false);
        statusView.setGravity(Gravity.CENTER);
        statusView.setPadding(0, 0, 0, dp(8));
        root.addView(statusView);

        toggleBtn = new Button(this);
        toggleBtn.setText("Parar monitoramento");
        toggleBtn.setOnClickListener(v -> {
            if (SpeedService.running) {
                prefs.edit().putBoolean("enabled", false).apply();
                SpeedService.stop(this);
            } else {
                prefs.edit().putBoolean("enabled", true).apply();
                if (Build.VERSION.SDK_INT >= 33
                        && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                                != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                } else {
                    SpeedService.start(this);
                }
            }
        });
        root.addView(toggleBtn);

        TextView interval = text("", 14, BLUE, true);
        interval.setGravity(Gravity.CENTER);
        interval.setPadding(0, dp(12), 0, dp(12));
        interval.setMinHeight(dp(48));
        String[] labels = new String[Monitor.OPTIONS.length];
        for (int i = 0; i < labels.length; i++) labels[i] = Monitor.OPTIONS[i] + " s";
        int selected = Monitor.optionIndex(prefs.getInt(Monitor.INTERVAL, 1));
        interval.setText("Intervalo de atualização: " + labels[selected] + " ▾");
        interval.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Intervalo de atualização")
                .setSingleChoiceItems(labels, Monitor.optionIndex(prefs.getInt(Monitor.INTERVAL, 1)),
                        (dialog, index) -> {
                            prefs.edit().putInt(Monitor.INTERVAL, Monitor.OPTIONS[index]).apply();
                            interval.setText("Intervalo de atualização: " + labels[index] + " ▾");
                            dialog.dismiss();
                        })
                .show());
        root.addView(interval);

        TextView note = text(
                "Com a tela apagada, o intervalo passa para 15 s. O app lê os contadores do sistema "
                + "(Wi-Fi + dados móveis juntos). Não tem permissão de internet e não "
                + "coleta nada. O uso do dia/mês é acumulado no aparelho enquanto o "
                + "monitoramento está ativo. Depois de reiniciar o celular, abra o app "
                + "uma vez para retomar.",
                12, MUT, false);
        note.setPadding(0, dp(16), 0, 0);
        root.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.addView(root);
        return scroll;
    }

    /** Gráfico simples: duas linhas (download verde, upload azul), escala automática. */
    static class ChartView extends View {
        private final Path path = new Path();
        private final Paint grid = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint downPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint upPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);

        ChartView(Context ctx) {
            super(ctx);
            grid.setColor(0xFF334155);
            grid.setStrokeWidth(1f);
            downPaint.setColor(ACC);
            downPaint.setStyle(Paint.Style.STROKE);
            downPaint.setStrokeWidth(3f);
            upPaint.setColor(BLUE);
            upPaint.setStyle(Paint.Style.STROKE);
            upPaint.setStrokeWidth(3f);
            label.setColor(MUT);
            label.setTextSize(28f);
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            for (int i = 1; i <= 3; i++) {
                float y = h * i / 4f;
                canvas.drawLine(0, y, w, y, grid);
            }
            double max = 1024;
            Monitor.History history = SpeedService.history;
            for (double v : history.down) if (v > max) max = v;
            for (double v : history.up) if (v > max) max = v;
            canvas.drawText(Fmt.speed(max), 4, 30, label);
            drawLine(canvas, history.down, max, downPaint);
            drawLine(canvas, history.up, max, upPaint);
        }

        private void drawLine(Canvas canvas, double[] hist, double max, Paint paint) {
            int w = getWidth(), h = getHeight();
            int n = hist.length;
            path.rewind();
            for (int i = 0; i < n; i++) {
                int idx = (SpeedService.history.pos + i) % n;
                float x = w * i / (float) (n - 1);
                float y = h - (float) (hist[idx] / max) * (h - 40) - 4;
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            canvas.drawPath(path, paint);
        }
    }
}
