package org.hk.flixly.model;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class SignupResponse {
    private String message;
    private SignupStatus status;

    public enum SignupStatus {
        CREATED,
        ACTIVATION_RESENT
    }

    public static SignupResponse created() {
        return created(true);
    }

    public static SignupResponse created(boolean mailSent) {
        return new SignupResponse(
                mailSent
                        ? "Hesabınız oluşturuldu. Lütfen e-posta kutunuzu kontrol ederek hesabınızı aktifleştirin."
                        : "Hesabınız oluşturuldu ancak aktivasyon e-postası gönderilemedi. SMTP yapılandırmasını kontrol edin veya daha sonra tekrar deneyin.",
                SignupStatus.CREATED
        );
    }

    public static SignupResponse activationResent() {
        return activationResent(true);
    }

    public static SignupResponse activationResent(boolean mailSent) {
        return new SignupResponse(
                mailSent
                        ? "Bu e-posta ile daha önce kayıt yapılmış ancak hesap henüz aktifleştirilmemiş. Aktivasyon maili tekrar gönderildi."
                        : "Hesap henüz aktif değil. Aktivasyon e-postası gönderilemedi (SMTP yapılandırılmamış veya hata).",
                SignupStatus.ACTIVATION_RESENT
        );
    }
}
