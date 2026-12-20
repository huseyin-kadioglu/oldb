package org.hk.flixly.model.enums;

public final class BestsellerListStatus {
    public static final String DRAFT = "DRAFT";
    public static final String PUBLISHED = "PUBLISHED";

    private BestsellerListStatus() {}

    public static boolean isValid(String raw) {
        return DRAFT.equals(raw) || PUBLISHED.equals(raw);
    }
}
