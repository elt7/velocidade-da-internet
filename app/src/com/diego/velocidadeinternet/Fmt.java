package com.diego.velocidadeinternet;

import java.util.Locale;

/** Formatação pt-BR de velocidade e volume. */
final class Fmt {
    private Fmt() {}

    /** Bytes/segundo -> "1,2 MB/s", "350 KB/s", "0 B/s". */
    static String speed(double bytesPerSec) {
        if (bytesPerSec < 1024) return String.format(Locale.forLanguageTag("pt-BR"), "%.0f B/s", bytesPerSec);
        if (bytesPerSec < 1024 * 1024)
            return String.format(Locale.forLanguageTag("pt-BR"), "%.0f KB/s", bytesPerSec / 1024);
        if (bytesPerSec < 1024.0 * 1024 * 1024)
            return String.format(Locale.forLanguageTag("pt-BR"), "%.1f MB/s", bytesPerSec / (1024 * 1024));
        return String.format(Locale.forLanguageTag("pt-BR"), "%.2f GB/s", bytesPerSec / (1024.0 * 1024 * 1024));
    }

    /** Versão curtinha para o ícone da barra de status: "1.2M", "350K", "0". */
    static String compact(double bytesPerSec) {
        if (bytesPerSec < 1024) return "0";
        if (bytesPerSec < 1024 * 1024) return String.format(Locale.US, "%.0fK", bytesPerSec / 1024);
        double mb = bytesPerSec / (1024 * 1024);
        if (mb < 10) return String.format(Locale.US, "%.1fM", mb);
        return String.format(Locale.US, "%.0fM", mb);
    }

    /** Bytes -> "1,23 GB", "450 MB", "12 KB". */
    static String volume(long bytes) {
        Locale pt = Locale.forLanguageTag("pt-BR");
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024) return String.format(pt, "%.0f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024 * 1024) return String.format(pt, "%.1f MB", bytes / (1024.0 * 1024));
        return String.format(pt, "%.2f GB", bytes / (1024.0 * 1024 * 1024));
    }

    /** Mbps para quem pensa em megabits (planos de internet). */
    static String mbps(double bytesPerSec) {
        return String.format(Locale.forLanguageTag("pt-BR"), "%.1f Mbps", bytesPerSec * 8 / 1_000_000);
    }
}
