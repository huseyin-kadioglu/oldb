package org.hk.flixly.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.rate-limit")
public class RateLimitProperties {

    private boolean enabled = true;
    private int windowSeconds = 60;
    private int authPerWindow = 20;
    private int commentPerWindow = 30;
    private int sensitivePerWindow = 10;

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public int getWindowSeconds() {
        return windowSeconds;
    }

    public void setWindowSeconds(int windowSeconds) {
        this.windowSeconds = windowSeconds;
    }

    public int getAuthPerWindow() {
        return authPerWindow;
    }

    public void setAuthPerWindow(int authPerWindow) {
        this.authPerWindow = authPerWindow;
    }

    public int getCommentPerWindow() {
        return commentPerWindow;
    }

    public void setCommentPerWindow(int commentPerWindow) {
        this.commentPerWindow = commentPerWindow;
    }

    public int getSensitivePerWindow() {
        return sensitivePerWindow;
    }

    public void setSensitivePerWindow(int sensitivePerWindow) {
        this.sensitivePerWindow = sensitivePerWindow;
    }
}
