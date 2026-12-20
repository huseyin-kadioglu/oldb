package org.hk.flixly.service.catalog;

import org.hk.flixly.model.enums.StoreCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StoreLinkUrlValidatorTest {

    private final StoreLinkUrlValidator validator = new StoreLinkUrlValidator();

    @Test
    void acceptsAmazonTrHttps() {
        String url = validator.validateAndNormalize(
                StoreCode.AMAZON_TR,
                "https://www.amazon.com.tr/dp/1234567890");
        assertTrue(url.startsWith("https://"));
    }

    @Test
    void acceptsKitapyurduHttps() {
        String url = validator.validateAndNormalize(
                StoreCode.KITAPYURDU,
                "https://www.kitapyurdu.com/kitap/ornek/1.html");
        assertEquals("https://www.kitapyurdu.com/kitap/ornek/1.html", url);
    }

    @Test
    void rejectsHttp() {
        assertThrows(IllegalArgumentException.class, () ->
                validator.validateAndNormalize(StoreCode.AMAZON_TR, "http://www.amazon.com.tr/dp/1"));
    }

    @Test
    void rejectsForeignHost() {
        assertThrows(IllegalArgumentException.class, () ->
                validator.validateAndNormalize(StoreCode.AMAZON_TR, "https://evil.example/x"));
    }

    @Test
    void rejectsAmazonCom() {
        assertThrows(IllegalArgumentException.class, () ->
                validator.validateAndNormalize(StoreCode.AMAZON_TR, "https://www.amazon.com/dp/1234567890"));
    }

    @Test
    void rejectsSearchPages() {
        assertThrows(IllegalArgumentException.class, () ->
                validator.validateAndNormalize(
                        StoreCode.AMAZON_TR,
                        "https://www.amazon.com.tr/s?k=kucuk+prens"));
        assertThrows(IllegalArgumentException.class, () ->
                validator.validateAndNormalize(
                        StoreCode.KITAPYURDU,
                        "https://www.kitapyurdu.com/index.php?route=product/search&filter_name=prens"));
    }

    @Test
    void extractsAsinOnlyFromDpPath() {
        assertEquals("1234567890", validator.extractAsin(
                StoreCode.AMAZON_TR, "https://www.amazon.com.tr/dp/1234567890"));
        assertEquals(null, validator.extractAsin(
                StoreCode.AMAZON_TR, "https://www.amazon.com.tr/kitap"));
    }

    @Test
    void rejectsWrongStoreHost() {
        assertThrows(IllegalArgumentException.class, () ->
                validator.validateAndNormalize(StoreCode.KITAPYURDU, "https://www.amazon.com.tr/dp/1"));
    }
}
