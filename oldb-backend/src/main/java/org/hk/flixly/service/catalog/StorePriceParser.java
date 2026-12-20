package org.hk.flixly.service.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hk.flixly.model.enums.StoreCode;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Extracts a customer-visible TRY price from a verified store product page.
 * Returns null when the page does not contain a reliable price.
 */
public final class StorePriceParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern LD_JSON = Pattern.compile(
            "<script[^>]*type=[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>",
            Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern AMAZON_AMOUNT = Pattern.compile(
            "customerVisiblePrice\\]\\[amount\\]\"\\s+value=\"([0-9]+(?:\\.[0-9]+)?)\"|value=\"([0-9]+(?:\\.[0-9]+)?)\"\\s+id=\"[^\"]*customerVisiblePrice\\]\\[amount\\]\"",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern KY_BADGE = Pattern.compile(
            "ky-pd-price-badge__label\">\\s*([0-9]+),\\s*<small>\\s*([0-9]{2})",
            Pattern.CASE_INSENSITIVE);

    private StorePriceParser() {}

    public static ParsedPrice parse(String storeCode, String html) {
        if (html == null || html.isBlank() || storeCode == null) {
            return null;
        }
        String code = StoreCode.normalize(storeCode);
        if (StoreCode.KITAPYURDU.equals(code)) {
            return parseKitapyurdu(html);
        }
        if (StoreCode.AMAZON_TR.equals(code)) {
            return parseAmazon(html);
        }
        return null;
    }

    private static ParsedPrice parseKitapyurdu(String html) {
        Matcher ld = LD_JSON.matcher(html);
        while (ld.find()) {
            ParsedPrice fromLd = priceFromJsonLd(ld.group(1));
            if (fromLd != null) {
                return fromLd;
            }
        }
        Matcher badge = KY_BADGE.matcher(html);
        if (badge.find()) {
            return parsed(badge.group(1) + "." + badge.group(2), "TRY");
        }
        return null;
    }

    private static ParsedPrice parseAmazon(String html) {
        Matcher amount = AMAZON_AMOUNT.matcher(html);
        if (amount.find()) {
            String raw = amount.group(1) != null ? amount.group(1) : amount.group(2);
            return parsed(raw, "TRY");
        }
        return null;
    }

    private static ParsedPrice priceFromJsonLd(String raw) {
        try {
            JsonNode root = MAPPER.readTree(raw);
            return findOfferPrice(root);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static ParsedPrice findOfferPrice(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isArray()) {
            for (JsonNode child : node) {
                ParsedPrice found = findOfferPrice(child);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }
        if (!node.isObject()) {
            return null;
        }
        if (node.has("@graph")) {
            ParsedPrice fromGraph = findOfferPrice(node.get("@graph"));
            if (fromGraph != null) {
                return fromGraph;
            }
        }
        JsonNode type = node.get("@type");
        boolean product = type != null && type.asText("").toLowerCase(Locale.ROOT).contains("product");
        if (product && node.has("offers")) {
            ParsedPrice offer = offerPrice(node.get("offers"));
            if (offer != null) {
                return offer;
            }
        }
        return offerPrice(node.get("offers"));
    }

    private static ParsedPrice offerPrice(JsonNode offers) {
        if (offers == null || offers.isNull()) {
            return null;
        }
        if (offers.isArray()) {
            for (JsonNode offer : offers) {
                ParsedPrice found = offerPrice(offer);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }
        if (!offers.isObject() || !offers.has("price")) {
            return null;
        }
        String currency = offers.has("priceCurrency") ? offers.get("priceCurrency").asText("TRY") : "TRY";
        return parsed(offers.get("price").asText(), currency);
    }

    private static ParsedPrice parsed(String raw, String currency) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            BigDecimal amount = new BigDecimal(raw.trim().replace(',', '.'));
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                return null;
            }
            String code = currency == null || currency.isBlank() ? "TRY" : currency.trim().toUpperCase(Locale.ROOT);
            return new ParsedPrice(amount, code);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public record ParsedPrice(BigDecimal amount, String currency) {}
}
