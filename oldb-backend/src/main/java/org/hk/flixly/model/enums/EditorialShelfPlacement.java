package org.hk.flixly.model.enums;

public final class EditorialShelfPlacement {
    public static final String HOME = "HOME";
    public static final String DISCOVER = "DISCOVER";
    public static final String BOTH = "BOTH";

    private EditorialShelfPlacement() {}

    public static boolean isValid(String raw) {
        return HOME.equals(raw) || DISCOVER.equals(raw) || BOTH.equals(raw);
    }

    public static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return BOTH;
        }
        String value = raw.trim().toUpperCase();
        if (!isValid(value)) {
            throw new IllegalArgumentException("Yayın alanı HOME, DISCOVER veya BOTH olmalı.");
        }
        return value;
    }

    public static String stored(String raw) {
        if (raw == null || raw.isBlank() || !isValid(raw.trim().toUpperCase())) {
            return BOTH;
        }
        return raw.trim().toUpperCase();
    }

    public static boolean showsOnHome(String raw) {
        String value = stored(raw);
        return HOME.equals(value) || BOTH.equals(value);
    }

    public static boolean showsOnDiscover(String raw) {
        String value = stored(raw);
        return DISCOVER.equals(value) || BOTH.equals(value);
    }
}
