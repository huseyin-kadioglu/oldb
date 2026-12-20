package org.hk.flixly.service.catalog;

import org.hk.flixly.model.entity.BookEntity;
import org.hk.flixly.repository.BookRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Dry-run only language audit. Does not mutate catalog rows.
 * Flags likely catalog-language mismatches (Turkish-script titles marked as non-tur).
 */
@Service
public class CatalogLanguageAuditService {

    private static final Pattern TR_SCRIPT = Pattern.compile("[ĞğÜüŞşİıÖöÇç]");

    private final BookRepository bookRepository;

    public CatalogLanguageAuditService(BookRepository bookRepository) {
        this.bookRepository = bookRepository;
    }

    public Map<String, Object> dryRunReport() {
        List<BookEntity> books = bookRepository.findAll();
        List<Map<String, Object>> candidates = new ArrayList<>();
        int turLang = 0;
        int trScriptTitles = 0;
        int mismatchSuggestTur = 0;

        for (BookEntity book : books) {
            String lang = book.getLanguage() != null ? book.getLanguage().trim().toLowerCase() : "";
            if ("tur".equals(lang) || "tr".equals(lang)) {
                turLang++;
            }
            boolean trScript = hasTrScript(book.getTitle()) || hasTrScript(book.getOriginalTitle());
            if (trScript) {
                trScriptTitles++;
            }
            // Suggest catalog language=tur only when title looks Turkish and language is a foreign original tag
            if (trScript && !lang.isBlank() && !"tur".equals(lang) && !"tr".equals(lang)) {
                mismatchSuggestTur++;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("bookId", book.getId());
                row.put("title", book.getTitle());
                row.put("currentLanguage", book.getLanguage());
                row.put("originalLanguage", book.getOriginalLanguage());
                row.put("suggestedCatalogLanguage", "tur");
                row.put("note", "Başlık Türkçe yazım içeriyor; language alanı muhtemelen orijinal dil. Toplu yazma yok.");
                candidates.add(row);
            }
        }

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("mode", "LANGUAGE_DRY_RUN");
        report.put("status", "COMPLETED");
        report.put("totalBooks", books.size());
        report.put("languageTurCount", turLang);
        report.put("turkishScriptTitleCount", trScriptTitles);
        report.put("suggestedCatalogLanguageFixes", mismatchSuggestTur);
        report.put("applied", false);
        report.put("candidates", candidates);
        return report;
    }

    private static boolean hasTrScript(String value) {
        return value != null && TR_SCRIPT.matcher(value).find();
    }
}
