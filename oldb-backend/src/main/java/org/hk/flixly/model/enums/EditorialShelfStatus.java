package org.hk.flixly.model.enums;

public final class EditorialShelfStatus {
    public static final String DRAFT = "DRAFT";
    public static final String PUBLISHED = "PUBLISHED";
    public static final String INACTIVE = "INACTIVE";

    private EditorialShelfStatus() {}

    public static boolean isValid(String raw) {
        return DRAFT.equals(raw) || PUBLISHED.equals(raw) || INACTIVE.equals(raw);
    }
}
