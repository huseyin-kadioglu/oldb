package org.hk.flixly.model.enums;

import java.util.Locale;

public enum ReportTargetType {
    COMMENT,
    USER;

    public static ReportTargetType from(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Şikâyet hedefi gerekli");
        }
        try {
            return ReportTargetType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Geçersiz şikâyet hedefi");
        }
    }
}
