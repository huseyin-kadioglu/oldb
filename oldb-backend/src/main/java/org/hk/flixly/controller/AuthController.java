package org.hk.flixly.controller;

import org.hk.flixly.config.AuthAppProperties;
import org.hk.flixly.model.ForgotPasswordRequest;
import org.hk.flixly.model.LoginResponse;
import org.hk.flixly.model.LoginUserDto;
import org.hk.flixly.model.LogoutRequest;
import org.hk.flixly.model.RefreshTokenRequest;
import org.hk.flixly.model.RegisterUserDto;
import org.hk.flixly.model.ResendActivationRequest;
import org.hk.flixly.model.ResetPasswordRequest;
import org.hk.flixly.model.SignupResponse;
import org.hk.flixly.model.SocialLoginRequest;
import org.hk.flixly.service.AppleSignInService;
import org.hk.flixly.service.AuthenticationService;
import org.hk.flixly.service.PasswordResetService;
import org.hk.flixly.service.RefreshTokenService;
import org.hk.flixly.service.SocialTokenVerifier;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@CrossOrigin
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthenticationService authenticationService;
    private final SocialTokenVerifier socialTokenVerifier;
    private final RefreshTokenService refreshTokenService;
    private final PasswordResetService passwordResetService;
    private final AuthAppProperties authAppProperties;
    private final AppleSignInService appleSignInService;

    public AuthController(
            AuthenticationService authenticationService,
            SocialTokenVerifier socialTokenVerifier,
            RefreshTokenService refreshTokenService,
            PasswordResetService passwordResetService,
            AuthAppProperties authAppProperties,
            AppleSignInService appleSignInService
    ) {
        this.authenticationService = authenticationService;
        this.socialTokenVerifier = socialTokenVerifier;
        this.refreshTokenService = refreshTokenService;
        this.passwordResetService = passwordResetService;
        this.authAppProperties = authAppProperties;
        this.appleSignInService = appleSignInService;
    }

    @PostMapping("/signup")
    public ResponseEntity<SignupResponse> register(@RequestBody RegisterUserDto dto) {
        SignupResponse response = authenticationService.signup(dto);
        return ResponseEntity.ok(response);
    }

    @GetMapping(value = "/activate", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> activateUser(@RequestParam String token) {
        boolean activated = authenticationService.activateUser(token);
        if (activated) {
            return ResponseEntity.ok(successHtml());
        }
        return ResponseEntity.badRequest().body(errorHtml());
    }

    @PostMapping("/resend-activation")
    public ResponseEntity<Map<String, String>> resendActivation(@RequestBody ResendActivationRequest request) {
        String message = authenticationService.resendActivation(request != null ? request.getEmail() : null);
        if (message != null && message.contains("gönderilemedi")) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("message", message));
        }
        return ResponseEntity.ok(Map.of("message", message));
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> authenticate(@RequestBody LoginUserDto dto) {
        return ResponseEntity.ok(authenticationService.login(dto));
    }

    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(@RequestBody RefreshTokenRequest request) {
        return ResponseEntity.ok(authenticationService.refresh(request != null ? request.getRefreshToken() : null));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(@RequestBody(required = false) LogoutRequest request) {
        refreshTokenService.revokeRawToken(request != null ? request.getRefreshToken() : null);
        return ResponseEntity.ok(Map.of("message", "Çıkış yapıldı."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(@RequestBody ForgotPasswordRequest request) {
        try {
            String message = passwordResetService.requestReset(request != null ? request.getEmail() : null);
            return ResponseEntity.ok(Map.of("message", message));
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("message", ex.getMessage()));
        }
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(@RequestBody ResetPasswordRequest request) {
        passwordResetService.resetPassword(
                request != null ? request.getToken() : null,
                request != null ? request.getNewPassword() : null
        );
        return ResponseEntity.ok(Map.of("message", "Şifreniz güncellendi. Yeni şifrenizle giriş yapabilirsiniz."));
    }

    @GetMapping("/providers")
    public Map<String, Object> providers() {
        return Map.of(
                "google", socialTokenVerifier.isGoogleEnabled(),
                "apple", socialTokenVerifier.isAppleEnabled(),
                "appleCodeExchange", appleSignInService.isCodeExchangeConfigured()
        );
    }

    @PostMapping("/social")
    public ResponseEntity<?> social(@RequestBody SocialLoginRequest request) {
        try {
            LoginResponse response = authenticationService.socialLogin(request);
            return ResponseEntity.ok(response);
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("message", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
    }

    private String loginUrl() {
        String url = authAppProperties.getFrontendLoginUrl();
        if (url != null && !url.isBlank()) {
            return url;
        }
        String scheme = authAppProperties.getAppDeepLinkScheme();
        if (scheme == null || scheme.isBlank()) {
            scheme = "oldb";
        }
        return scheme + "://home";
    }

    private String successHtml() {
        String openApp = loginUrl();
        return new StringBuilder()
                .append("<html><head>")
                .append("<meta charset='UTF-8'/>")
                .append("<meta name='viewport' content='width=device-width, initial-scale=1'/>")
                .append("<title>Hesap Aktifleştirildi</title>")
                .append("<style>")
                .append("body { margin:0; font-family: system-ui, sans-serif; ")
                .append("background-color:#1a120b; color:#f3e6d8; ")
                .append("display:flex; justify-content:center; align-items:center; min-height:100vh; }")
                .append(".card { background:#241910; padding:40px; border-radius:16px; ")
                .append("width:min(420px, 92vw); text-align:center; border:1px solid #3a2f26; }")
                .append("h2 { color:#d4a574; font-family:Georgia,serif; font-weight:600; margin-bottom:20px; }")
                .append("p { color:#b9a894; font-size:1.05rem; margin-bottom:28px; }")
                .append("a { display:inline-block; background:#d4a574; color:#1a120b; ")
                .append("padding:12px 20px; border-radius:8px; text-decoration:none; font-size:1rem; font-weight:600; }")
                .append("</style>")
                .append("<script>setTimeout(function(){location.href='").append(openApp).append("';},400);</script>")
                .append("</head><body>")
                .append("<div class='card'>")
                .append("<h2>Hesabınız Aktifleştirildi</h2>")
                .append("<p>OLDB uygulamasından giriş yapabilirsiniz.</p>")
                .append("<a href='").append(openApp).append("'>Uygulamayı aç</a>")
                .append("</div>")
                .append("</body></html>")
                .toString();
    }

    private String errorHtml() {
        return new StringBuilder()
                .append("<html><head>")
                .append("<meta charset='UTF-8'/>")
                .append("<title>Aktivasyon Hatası</title>")
                .append("<style>")
                .append("body { margin:0; font-family: Graphik-Light-Web, sans-serif; ")
                .append("background-color:#1e242b; color:#ffffff; ")
                .append("display:flex; justify-content:center; align-items:center; height:100vh; }")
                .append(".card { background:#2a2f38; padding:40px; border-radius:16px; ")
                .append("width:420px; text-align:center; box-shadow:0 4px 20px rgba(0,0,0,0.4); }")
                .append("h2 { color:#ff5c5c; font-weight:400; margin-bottom:20px; }")
                .append("p { color:#aaa; font-size:1.1rem; margin-bottom:10px; }")
                .append("</style>")
                .append("</head><body>")
                .append("<div class='card'>")
                .append("<h2>Aktivasyon Başarısız</h2>")
                .append("<p>Geçersiz veya süresi dolmuş bir aktivasyon linki.</p>")
                .append("</div>")
                .append("</body></html>")
                .toString();
    }
}
