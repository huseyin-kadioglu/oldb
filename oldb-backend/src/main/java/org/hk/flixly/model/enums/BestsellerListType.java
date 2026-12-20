package org.hk.flixly.model.enums;

public final class BestsellerListType {
    public static final String WEEKLY = "WEEKLY";
    public static final String MONTHLY = "MONTHLY";

    private BestsellerListType() {}

    public static boolean isValid(String raw) {
        return WEEKLY.equals(raw) || MONTHLY.equals(raw);
    }
}
