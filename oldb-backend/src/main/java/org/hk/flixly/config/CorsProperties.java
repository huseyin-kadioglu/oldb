package org.hk.flixly.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.cors")
public class CorsProperties {

    /**
     * Comma-separated origin patterns, e.g. {@code http://localhost:*,https://app.example.com}.
     */
    private String allowedOriginPatterns =
            "http://localhost:*,http://127.0.0.1:*,https://*.exp.direct,https://*.trycloudflare.com";

    public String getAllowedOriginPatterns() {
        return allowedOriginPatterns;
    }

    public void setAllowedOriginPatterns(String allowedOriginPatterns) {
        this.allowedOriginPatterns = allowedOriginPatterns;
    }
}
