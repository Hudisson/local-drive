package com.hudisson.localdrive.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hudisson.localdrive.dto.AuthDtos.RegisterRequest;
import com.hudisson.localdrive.entity.TokenPurpose;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.mail.AccountMailService;
import com.hudisson.localdrive.repository.UserAccountRepository;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock UserAccountRepository users;
    @Mock AccountTokenService tokens;
    @Mock AccountMailService mail;
    @Mock PasswordEncoder passwordEncoder;
    @Mock AuthenticationManager authenticationManager;
    @Mock SecurityContextRepository securityContextRepository;
    @Mock ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionRepository;

    AuthService auth;

    @BeforeEach
    void setUp() {
        auth = new AuthService(users, tokens, mail, passwordEncoder, authenticationManager,
                securityContextRepository, sessionRepository, 5368709120L);
    }

    @Test
    void cadastroNovoCriaUsuarioPendenteEEnviaConfirmacao() {
        when(users.existsByEmail("hudisson@exemplo.com")).thenReturn(false);
        when(passwordEncoder.encode("senha-segura")).thenReturn("hash");
        when(users.save(any(UserAccount.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(tokens.issue(any(), any(TokenPurpose.class), any(Duration.class))).thenReturn("token123");

        auth.register(new RegisterRequest("Hudisson", " Hudisson@Exemplo.com ", "senha-segura"));

        verify(mail).sendEmailConfirmation("Hudisson", "hudisson@exemplo.com", "token123");
    }

    @Test
    void cadastroComEmailExistenteNaoRevelaNemEnviaEmail() {
        when(users.existsByEmail("hudisson@exemplo.com")).thenReturn(true);

        auth.register(new RegisterRequest("Hudisson", "hudisson@exemplo.com", "senha-segura"));

        verify(users, never()).save(any());
        verify(mail, never()).sendEmailConfirmation(any(), any(), any());
    }
}
