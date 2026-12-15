package org.hk.flixly.service;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Lightweight spam / abuse heuristics for user-authored text.
 * Not a substitute for human moderation.
 */
@Component
public class ContentFilter {

    private static final Pattern URL_SPAM = Pattern.compile(
            "(https?://|www\\.)\\S+", Pattern.CASE_INSENSITIVE);
    private static final Pattern REPEAT_CHARS = Pattern.compile("(.)\\1{7,}");
    private static final List<String> BLOCKED_TERMS = List.of(
            "viagra", "casino bet", "xxx-adult", "free bitcoin", "click here now"
    );

    public void validateUserText(String raw, String fieldLabel) {
        String text = raw == null ? "" : raw.trim();
        if (text.isEmpty()) {
            return;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        long urlCount = URL_SPAM.matcher(text).results().count();
        if (urlCount >= 3) {
            throw new IllegalArgumentException(fieldLabel + " çok fazla bağlantı içeriyor.");
        }
        if (REPEAT_CHARS.matcher(text).find()) {
            throw new IllegalArgumentException(fieldLabel + " spam gibi görünüyor.");
        }
        for (String term : BLOCKED_TERMS) {
            if (lower.contains(term)) {
                throw new IllegalArgumentException(fieldLabel + " uygunsuz veya spam içerik içeriyor.");
            }
        }
    }
}
