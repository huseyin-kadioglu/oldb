package org.hk.flixly.model.enums;

public final class CatalogMatchConfidence {
    private CatalogMatchConfidence() {}

    /** Safe to treat as the same work automatically (OL key or shared ISBN identity). */
    public static final String EXACT = "EXACT";
    /** Strong title+author signal — update allowed, still no delete/recreate. */
    public static final String LIKELY = "LIKELY";
    /** Must wait for admin merge approval. */
    public static final String AMBIGUOUS = "AMBIGUOUS";
    /** No existing row. */
    public static final String NONE = "NONE";
}
