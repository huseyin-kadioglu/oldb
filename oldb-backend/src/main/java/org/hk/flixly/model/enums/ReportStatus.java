package org.hk.flixly.model.enums;

import java.util.Locale;

public enum ReportStatus {
    PENDING,
    REJECTED,
    RESOLVED,
    CONTENT_REMOVED;

    public static ReportStatus from(String raw) {
        if (raw == null || raw.isBlank()) {
            return PENDING;
        }
        try {
            return ReportStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Geçersiz şikâyet durumu");
        }
    }
}
