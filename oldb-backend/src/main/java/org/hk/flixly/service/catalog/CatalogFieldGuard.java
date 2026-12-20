package org.hk.flixly.service.catalog;

import org.hk.flixly.model.entity.AuthorEntity;
import org.hk.flixly.model.entity.BookEntity;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Protects staff/manual catalog edits from being overwritten by external imports.
 * Locked field names are stored in {@code manually_edited_fields} (comma-separated).
 */
@Component
public class CatalogFieldGuard {

    public static final String TITLE = "title";
    public static final String ORIGINAL_TITLE = "originalTitle";
    public static final String COVER_URL = "coverUrl";
    public static final String DESCRIPTION = "description";
    public static final String ISBN = "isbn";
    public static final String LANGUAGE = "language";
    public static final String ORIGINAL_LANGUAGE = "originalLanguage";
    public static final String GENRES = "genres";
    public static final String PAGE_COUNT = "pageCount";
    public static final String AUTHOR_ID = "authorId";
    public static final String OPEN_LIBRARY_KEY = "openLibraryKey";
    public static final String PORTRAIT = "portrait";
    public static final String NAME = "name";
    public static final String COUNTRY = "country";
    public static final String BIRTH_YEAR = "birthYear";
    public static final String DEATH_YEAR = "deathYear";

    public Set<String> lockedFields(String raw) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public boolean isLocked(BookEntity book, String field) {
        return lockedFields(book.getManuallyEditedFields()).contains(field);
    }

    public boolean isLocked(AuthorEntity author, String field) {
        return lockedFields(author.getManuallyEditedFields()).contains(field);
    }

    public void markBookEdited(BookEntity book, String... fields) {
        Set<String> next = new LinkedHashSet<>(lockedFields(book.getManuallyEditedFields()));
        for (String field : fields) {
            if (field != null && !field.isBlank()) {
                next.add(field.trim());
            }
        }
        book.setManuallyEditedFields(String.join(",", next));
    }

    public void markAuthorEdited(AuthorEntity author, String... fields) {
        Set<String> next = new LinkedHashSet<>(lockedFields(author.getManuallyEditedFields()));
        for (String field : fields) {
            if (field != null && !field.isBlank()) {
                next.add(field.trim());
            }
        }
        author.setManuallyEditedFields(String.join(",", next));
    }

    /** Import may fill only when blank and not manually locked. */
    public boolean canImportFill(BookEntity book, String field, Object currentValue) {
        if (isLocked(book, field)) {
            return false;
        }
        return isBlankValue(currentValue);
    }

    public boolean canImportFill(AuthorEntity author, String field, Object currentValue) {
        if (isLocked(author, field)) {
            return false;
        }
        return isBlankValue(currentValue);
    }

    public static String normalizeTitle(String value) {
        if (value == null) {
            return "";
        }
        String lowered = value
                .replace('İ', 'i')
                .replace('I', 'i')
                .replace('ı', 'i')
                .toLowerCase(Locale.ROOT);
        return lowered
                .replaceAll("[^\\p{IsAlphabetic}\\p{IsDigit}\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    public static boolean sameText(String a, String b) {
        return Objects.equals(normalizeTitle(a), normalizeTitle(b));
    }

    private static boolean isBlankValue(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof String s) {
            return s.isBlank();
        }
        return false;
    }
}
