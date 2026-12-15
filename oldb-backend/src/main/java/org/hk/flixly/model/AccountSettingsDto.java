package org.hk.flixly.model;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class AccountSettingsDto {
    private String email;
    private String username;
    private String fullName;
    /** EMAIL | GOOGLE | APPLE */
    private String authProvider;
    private boolean canChangePassword;
    private boolean socialAccount;
}
