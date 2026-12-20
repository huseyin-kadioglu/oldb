package org.hk.flixly.service.catalog;

import org.hk.flixly.model.enums.StoreCode;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class StoreLinkUrlValidator {

    private static final Map<String, Set<String>> ALLOWED_HOSTS = Map.of(
            StoreCode.AMAZON_TR, Set.of(
                    "www.amazon.com.tr",
                    "amazon.com.tr",
                    "amzn.eu",
                    "amzn.to"
            ),
            StoreCode.KITAPYURDU, Set.of(
                    "www.kitapyurdu.com",
                    "kitapyurdu.com"
            )
    );

    public String validateAndNormalize(String storeCode, String rawUrl) {
        String code = StoreCode.normalize(storeCode);
        if (!StoreCode.isValid(code)) {
            throw new IllegalArgumentException("Desteklenmeyen mağaza: " + storeCode);
        }
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new IllegalArgumentException("Ürün URL'si zorunludur.");
        }
        String trimmed = rawUrl.trim();
        URI uri;
        try {
            uri = URI.create(trimmed);
        } catch (Exception e) {
            throw new IllegalArgumentException("Geçersiz URL.");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("Yalnızca HTTPS bağlantılara izin verilir.");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalArgumentException("URL host bilgisi eksik.");
        }
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        Set<String> allowed = ALLOWED_HOSTS.get(code);
        boolean ok = allowed.stream().anyMatch(normalizedHost::equals)
                || allowed.stream().anyMatch(a -> normalizedHost.endsWith("." + a));
        if (!ok) {
            throw new IllegalArgumentException(
                    "Bu mağaza için izin verilen alan adı değil: " + normalizedHost);
        }
        if (isSearchPage(code, uri)) {
            throw new IllegalArgumentException(
                    "Arama sayfası ürün linki olarak kaydedilemez. Doğrulanmış ürün sayfasını girin.");
        }
        return uri.toString();
    }

    /** ASIN only when a verified Amazon product URL contains /dp/ or /gp/product/. */
    public String extractAsin(String storeCode, String productUrl) {
        String code = StoreCode.normalize(storeCode);
        if (!StoreCode.AMAZON_TR.equals(code) || productUrl == null || productUrl.isBlank()) {
            return null;
        }
        URI uri;
        try {
            uri = URI.create(productUrl.trim());
        } catch (Exception e) {
            return null;
        }
        String path = uri.getPath() == null ? "" : uri.getPath();
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("/(?:dp|gp/product)/([A-Z0-9]{10})(?:/|$)", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(path);
        return matcher.find() ? matcher.group(1).toUpperCase(Locale.ROOT) : null;
    }

    private static boolean isSearchPage(String storeCode, URI uri) {
        String path = uri.getPath() == null ? "" : uri.getPath().toLowerCase(Locale.ROOT);
        String query = uri.getQuery() == null ? "" : uri.getQuery().toLowerCase(Locale.ROOT);
        if (StoreCode.AMAZON_TR.equals(storeCode)) {
            return path.equals("/s") || path.startsWith("/s/") || query.contains("field-keywords=");
        }
        if (StoreCode.KITAPYURDU.equals(storeCode)) {
            return query.contains("route=product/search") || path.contains("/arama");
        }
        return false;
    }

    public String displayName(String storeCode) {
        String code = StoreCode.normalize(storeCode);
        return switch (code) {
            case StoreCode.AMAZON_TR -> "Amazon";
            case StoreCode.KITAPYURDU -> "Kitapyurdu";
            default -> code;
        };
    }
}
