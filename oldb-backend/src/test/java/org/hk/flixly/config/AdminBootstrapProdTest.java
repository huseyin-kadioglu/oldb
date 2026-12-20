package org.hk.flixly.config;

import org.hk.flixly.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminBootstrapProdTest {

    @Test
    void prodProfileDoesNotCreateOrElevateLocalAdmin() {
        UserRepository users = mock(UserRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        Environment environment = mock(Environment.class);
        when(environment.acceptsProfiles(Profiles.of("prod"))).thenReturn(true);

        new AdminBootstrap(users, encoder, environment).run(null);

        verify(users, never()).findByEmail(any());
        verify(users, never()).save(any());
    }
}
