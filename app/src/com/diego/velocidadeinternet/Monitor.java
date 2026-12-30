package com.diego.velocidadeinternet;

/** Regras de atualização independentes do Android. Todos os tempos em milissegundos. */
final class Monitor {
    static final String INTERVAL = "intervalSeconds";
    static final int[] OPTIONS = {1, 2, 5, 10};

    static int optionIndex(int seconds) {
        for (int i = 0; i < OPTIONS.length; i++) if (seconds == OPTIONS[i]) return i;
        return 0;
    }

    static long interval(int seconds, boolean interactive) {
        return interactive ? OPTIONS[optionIndex(seconds)] * 1000L : 15000L;
    }

    static long delay(int seconds, boolean interactive, boolean waking, long elapsed) {
        long period = waking && interactive ? 1000L : interval(seconds, interactive);
        return Math.max(0, period - elapsed);
    }

    static double smoothedRate(double previous, long bytes, long elapsed) {
        double seconds = Math.max(0.1, elapsed / 1000.0);
        return previous * 0.4 + (bytes / seconds) * 0.6;
    }

    static final class NotificationState {
        private String icon, title, text;

        boolean needsIcon(String value) { return !value.equals(icon); }

        boolean update(String value, String newTitle, String newText) {
            if (!needsIcon(value) && newTitle.equals(title) && newText.equals(text)) return false;
            icon = value;
            title = newTitle;
            text = newText;
            return true;
        }
    }

    // Um ponto por segundo. Uma leitura longa representa a média de todo o intervalo.
    static final class History {
        final double[] down = new double[60], up = new double[60];
        int pos;
        private long lastSecond;

        void reset(long now) {
            java.util.Arrays.fill(down, 0);
            java.util.Arrays.fill(up, 0);
            pos = 0;
            lastSecond = now / 1000;
        }

        void add(long now, double rx, double tx) {
            long second = now / 1000;
            long count = Math.min(second - lastSecond, down.length);
            for (int i = 0; i < count; i++) {
                down[pos] = rx;
                up[pos] = tx;
                pos = (pos + 1) % down.length;
            }
            lastSecond = second;
        }
    }
}
