package org.hk.flixly.service.catalog;

import org.hk.flixly.model.enums.StoreCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;

@Component
public class StorePriceFetcher {

    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";

    private final StoreLinkUrlValidator urlValidator;
    private final HttpClient httpClient;
    private final boolean enabled;

    public StorePriceFetcher(
            StoreLinkUrlValidator urlValidator,
            @Value("${catalog.store.price-fetch-enabled:true}") boolean enabled) {
        this.urlValidator = urlValidator;
        this.enabled = enabled;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(4))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public StorePriceParser.ParsedPrice fetch(String storeCode, String productUrl) {
        if (!enabled || productUrl == null || productUrl.isBlank()) {
            return null;
        }
        try {
            String safeUrl = urlValidator.validateAndNormalize(storeCode, productUrl);
            String code = StoreCode.normalize(storeCode);
            if (StoreCode.AMAZON_TR.equals(code)) {
                StorePriceParser.ParsedPrice fromCurl = StorePriceParser.parse(code, fetchHtmlWithCurl(safeUrl));
                if (fromCurl != null) {
                    return fromCurl;
                }
                return StorePriceParser.parse(code, fetchHtml(safeUrl));
            }
            StorePriceParser.ParsedPrice parsed = StorePriceParser.parse(code, fetchHtml(safeUrl));
            if (parsed != null) {
                return parsed;
            }
            return StorePriceParser.parse(code, fetchHtmlWithCurl(safeUrl));
        } catch (Exception ignored) {
            return null;
        }
    }

    private String fetchHtml(String safeUrl) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(safeUrl))
                .timeout(Duration.ofSeconds(6))
                .header("User-Agent", USER_AGENT)
                .header("Accept", "text/html,application/xhtml+xml")
                .header("Accept-Language", "tr-TR,tr;q=0.9")
                .header("Accept-Encoding", "identity")
                .GET()
                .build();
        HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() < 200 || response.statusCode() >= 400) {
            return "";
        }
        return decodeBody(response.body());
    }

    private String fetchHtmlWithCurl(String safeUrl) {
        String binary = curlBinary();
        if (binary == null) {
            return "";
        }
        Path tempFile = null;
        try {
            tempFile = Files.createTempFile("oldb-store-price-", ".html");
            List<String> command = new ArrayList<>();
            command.add(binary);
            command.add("-sS");
            command.add("-L");
            command.add("--max-time");
            command.add("12");
            command.add("-A");
            command.add(USER_AGENT);
            command.add("-H");
            command.add("Accept-Language: tr-TR,tr;q=0.9");
            command.add("-H");
            command.add("Accept-Encoding: identity");
            command.add("-o");
            command.add(tempFile.toAbsolutePath().toString());
            command.add(safeUrl);
            Process process = new ProcessBuilder(command)
                    .redirectErrorStream(true)
                    .start();
            process.getInputStream().readAllBytes();
            boolean finished = process.waitFor(15, TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                return "";
            }
            if (process.exitValue() != 0 || !Files.exists(tempFile)) {
                return "";
            }
            return decodeBody(Files.readAllBytes(tempFile));
        } catch (Exception ignored) {
            return "";
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (Exception ignored) {
                    // Temp cleanup is best-effort.
                }
            }
        }
    }

    private static String curlBinary() {
        String os = System.getProperty("os.name", "").toLowerCase();
        return os.contains("win") ? "curl.exe" : "curl";
    }

    private static String decodeBody(byte[] body) throws Exception {
        if (body == null || body.length == 0) {
            return "";
        }
        if (body.length >= 2 && body[0] == (byte) 0x1f && body[1] == (byte) 0x8b) {
            try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(body))) {
                return new String(gzip.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        return new String(body, StandardCharsets.UTF_8);
    }
}
