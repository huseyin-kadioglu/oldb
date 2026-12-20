package org.hk.flixly.service.catalog;

import org.hk.flixly.model.enums.StoreCode;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class StorePriceParserTest {

    @Test
    void readsKitapyurduJsonLdOffer() {
        String html = """
                <script type="application/ld+json">{"@graph":[{"@type":"Product","offers":{"@type":"Offer","price":42.9,"priceCurrency":"TRY"}}]}</script>
                """;
        StorePriceParser.ParsedPrice price = StorePriceParser.parse(StoreCode.KITAPYURDU, html);
        assertEquals(new BigDecimal("42.9"), price.amount());
        assertEquals("TRY", price.currency());
    }

    @Test
    void readsAmazonCustomerVisiblePrice() {
        String html = """
                <input type="hidden" name="items[0.base][customerVisiblePrice][amount]" value="48.52" id="items[0.base][customerVisiblePrice][amount]"/>
                <span class="a-offscreen">53,91TL</span>
                """;
        StorePriceParser.ParsedPrice price = StorePriceParser.parse(StoreCode.AMAZON_TR, html);
        assertEquals(new BigDecimal("48.52"), price.amount());
        assertEquals("TRY", price.currency());
    }

    @Test
    void missingPriceStaysNull() {
        assertNull(StorePriceParser.parse(StoreCode.AMAZON_TR, "<html>no price</html>"));
        assertNull(StorePriceParser.parse(StoreCode.KITAPYURDU, "<html>no price</html>"));
    }
}
