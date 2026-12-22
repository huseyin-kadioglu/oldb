package org.hk.flixly.service;

import org.hk.flixly.config.AuthAppProperties;
import org.hk.flixly.model.LoginUserDto;
import org.hk.flixly.model.RegisterUserDto;
import org.hk.flixly.model.SignupResponse;
import org.hk.flixly.model.UserEntity;
import org.hk.flixly.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationServiceMailTest {

    @Mock UserRepository userRepository;
    @Mock AuthenticationManager authenticationManager;
    @Mock MailService mailService;
    @Mock SocialTokenVerifier socialTokenVerifier;
    @Mock JwtService jwtService;
    @Mock RefreshTokenService refreshTokenService;
    @Mock AppleSignInService appleSignInService;

    private AuthenticationService service;

    @BeforeEach
    void setUp() {
        service = new AuthenticationService(
                userRepository,
                authenticationManager,
                new BCryptPasswordEncoder(),
                mailService,
                socialTokenVerifier,
                jwtService,
                refreshTokenService,
                new AuthAppProperties(),
                appleSignInService
        );
    }

    @Test
    void signupWithoutSmtpDoesNotClaimMailSent() {
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("ada_ok")).thenReturn(Optional.empty());
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(mailService.isConfigured()).thenReturn(false);

        SignupResponse response = service.signup(register("ada@example.com", "Ada_Ok", "password1"));

        assertEquals(SignupResponse.SignupStatus.CREATED, response.getStatus());
        assertTrue(response.getMessage().contains("gönderilemedi"));
        assertFalse(response.getMessage().contains("e-posta kutunuzu kontrol"));
        verify(mailService, never()).sendHtmlEmail(any());
    }

    @Test
    void signupWithSmtpSendsActivationMail() {
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.empty());
        when(userRepository.findByUsername("ada_ok")).thenReturn(Optional.empty());
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(mailService.isConfigured()).thenReturn(true);

        SignupResponse response = service.signup(register("ada@example.com", "ada_ok", "password1"));

        assertTrue(response.getMessage().contains("aktifleştirin"));
        verify(mailService).sendHtmlEmail(any());
    }

    @Test
    void inactiveLoginIsRejectedAfterValidPassword() {
        LoginUserDto login = new LoginUserDto();
        login.setEmail("ada@example.com");
        login.setPassword("password1");
        when(authenticationManager.authenticate(any(UsernamePasswordAuthenticationToken.class)))
                .thenReturn(null);
        when(userRepository.findByEmailAndStatus("ada@example.com", true)).thenReturn(Optional.empty());

        assertThrows(org.springframework.security.authentication.DisabledException.class,
                () -> service.login(login));
    }

    @Test
    void resendWithoutSmtpDoesNotClaimMailSent() {
        UserEntity user = new UserEntity();
        user.setEmail("ada@example.com");
        user.setStatus(false);
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(user));
        when(mailService.isConfigured()).thenReturn(false);

        String message = service.resendActivation("ada@example.com");
        assertTrue(message.contains("SMTP"));
        verify(mailService, never()).sendHtmlEmail(any());
    }

    @Test
    void signupOnPendingAccountKeepsOriginalPasswordAndResendsMail() {
        UserEntity pending = new UserEntity();
        pending.setEmail("ada@example.com");
        pending.setPassword("original-hash");
        pending.setFullName(null);
        pending.setStatus(false);
        when(userRepository.findByEmail("ada@example.com")).thenReturn(Optional.of(pending));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(mailService.isConfigured()).thenReturn(true);

        service.signup(register("ada@example.com", "ada_ok", "attacker-pass1"));

        assertEquals("original-hash", pending.getPassword());
        assertEquals(null, pending.getFullName());
        verify(mailService).sendHtmlEmail(any());
    }

    private static RegisterUserDto register(String email, String username, String password) {
        RegisterUserDto dto = new RegisterUserDto();
        dto.setEmail(email);
        dto.setUsername(username);
        dto.setPassword(password);
        dto.setFullName("Ada");
        return dto;
    }
}
