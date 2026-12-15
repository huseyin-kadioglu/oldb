package org.hk.flixly.model.enums;

import java.util.Locale;

public enum ReportReason {
    ABUSE,
    SPAM,
    INAPPROPRIATE,
    UNMARKED_SPOILER,
    OTHER;

    public static ReportReason from(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Şikâyet nedeni gerekli");
        }
        try {
            return ReportReason.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Geçersiz şikâyet nedeni");
        }
    }

    public String labelTr() {
        return switch (this) {
            case ABUSE -> "Hakaret veya taciz";
            case SPAM -> "Spam";
            case INAPPROPRIATE -> "Uygunsuz içerik";
            case UNMARKED_SPOILER -> "İşaretlenmemiş spoiler";
            case OTHER -> "Diğer";
        };
    }
}
