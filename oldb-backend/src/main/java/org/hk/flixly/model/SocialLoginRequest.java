package org.hk.flixly.model;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SocialLoginRequest {
    /** GOOGLE | APPLE */
    private String provider;
    private String idToken;
    /** Client session nonce used when the identity token was requested. */
    private String nonce;
    /** Apple authorization code — exchanged server-side for refresh/revoke support. */
    private String authorizationCode;
    /** Apple may only send the person's name on the first authorization. */
    private String fullName;
    /** Required only when completing a new social registration. */
    private String username;
    private String registrationToken;
}
