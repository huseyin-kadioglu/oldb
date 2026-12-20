package org.hk.flixly.model.enums;

import java.util.Locale;
import java.util.Set;

public final class StoreCode {
    public static final String AMAZON_TR = "AMAZON_TR";
    public static final String KITAPYURDU = "KITAPYURDU";

    private static final Set<String> ALL = Set.of(AMAZON_TR, KITAPYURDU);

    private StoreCode() {}

    public static boolean isValid(String raw) {
        return raw != null && ALL.contains(raw.trim().toUpperCase(Locale.ROOT));
    }

    public static String normalize(String raw) {
        if (raw == null) return null;
        return raw.trim().toUpperCase(Locale.ROOT);
    }
}
