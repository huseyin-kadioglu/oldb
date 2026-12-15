package org.hk.flixly.model;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DeleteAccountRequest {
    /** Required for email/password accounts. */
    private String password;
    /** Required for Google/Apple accounts — fresh identity token. */
    private String idToken;
    private String nonce;
    /** Optional Apple authorization code (improves revoke coverage). */
    private String authorizationCode;
    /** Must be true — client acknowledges irreversible deletion. */
    private boolean confirmed;
}
