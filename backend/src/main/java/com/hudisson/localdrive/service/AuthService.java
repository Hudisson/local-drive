package com.hudisson.localdrive.service;

import com.hudisson.localdrive.dto.AuthDtos.ChangePasswordRequest;
import com.hudisson.localdrive.dto.AuthDtos.LoginRequest;
import com.hudisson.localdrive.dto.AuthDtos.RegisterRequest;
import com.hudisson.localdrive.dto.AuthDtos.ResetPasswordRequest;
import com.hudisson.localdrive.entity.AccountToken;
import com.hudisson.localdrive.entity.TokenPurpose;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.entity.UserStatus;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.mail.AccountMailService;
import com.hudisson.localdrive.repository.UserAccountRepository;
import com.hudisson.localdrive.security.AppUserDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.time.Duration;
import java.util.Locale;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    static final Duration CONFIRMATION_TTL = Duration.ofHours(24);
    static final Duration RESET_TTL = Duration.ofMinutes(60);
    static final Duration RESEND_COOLDOWN = Duration.ofSeconds(60);

    private final UserAccountRepository users;
    private final AccountTokenService tokens;
    private final AccountMailService mail;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository securityContextRepository;
    private final ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionRepository;
    private final long defaultQuotaBytes;

    public AuthService(
            UserAccountRepository users,
            AccountTokenService tokens,
            AccountMailService mail,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            SecurityContextRepository securityContextRepository,
            ObjectProvider<FindByIndexNameSessionRepository<? extends Session>> sessionRepository,
            @Value("${app.quota.default-bytes:5368709120}") long defaultQuotaBytes) {
        this.users = users;
        this.tokens = tokens;
        this.mail = mail;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.securityContextRepository = securityContextRepository;
        this.sessionRepository = sessionRepository;
        this.defaultQuotaBytes = defaultQuotaBytes;
    }

    @Transactional
    public void register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (users.existsByEmail(email)) {
            // Resposta generica: nao revelar se o e-mail ja tem conta.
            return;
        }
        UserAccount user = users.save(new UserAccount(
                request.name().trim(),
                email,
                passwordEncoder.encode(request.password()),
                defaultQuotaBytes));
        String token = tokens.issue(user, TokenPurpose.EMAIL_CONFIRMATION, CONFIRMATION_TTL);
        mail.sendEmailConfirmation(user.getName(), user.getEmail(), token);
    }

    @Transactional
    public void confirmEmail(String rawToken) {
        AccountToken token = tokens.consume(rawToken, TokenPurpose.EMAIL_CONFIRMATION);
        UserAccount user = token.getUser();
        if (user.getStatus() == UserStatus.PENDING_CONFIRMATION) {
            user.confirmEmail();
        }
    }

    @Transactional
    public void resendConfirmation(String rawEmail) {
        users.findByEmail(normalizeEmail(rawEmail))
                .filter(user -> user.getStatus() == UserStatus.PENDING_CONFIRMATION)
                .filter(user -> !tokens.issuedRecently(user, TokenPurpose.EMAIL_CONFIRMATION, RESEND_COOLDOWN))
                .ifPresent(user -> {
                    String token = tokens.issue(user, TokenPurpose.EMAIL_CONFIRMATION, CONFIRMATION_TTL);
                    mail.sendEmailConfirmation(user.getName(), user.getEmail(), token);
                });
    }

    @Transactional
    public UserAccount login(LoginRequest request, HttpServletRequest httpRequest,
                             jakarta.servlet.http.HttpServletResponse httpResponse) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(normalizeEmail(request.email()), request.password()));
        } catch (DisabledException ex) {
            throw new ApiException(HttpStatus.FORBIDDEN, "EMAIL_NOT_CONFIRMED",
                    "Confirme seu e-mail antes de entrar. Verifique sua caixa de entrada.");
        } catch (LockedException ex) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_BLOCKED",
                    "Sua conta esta bloqueada. Entre em contato com o administrador.");
        } catch (BadCredentialsException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                    "E-mail ou senha invalidos.");
        }

        HttpSession existing = httpRequest.getSession(false);
        if (existing != null) {
            httpRequest.changeSessionId();
        }
        httpRequest.getSession(true);

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);

        AppUserDetails principal = (AppUserDetails) authentication.getPrincipal();
        UserAccount user = users.findById(principal.getId()).orElseThrow();
        user.registerLogin();
        return user;
    }

    public void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
    }

    @Transactional
    public void forgotPassword(String rawEmail) {
        users.findByEmail(normalizeEmail(rawEmail))
                .filter(user -> user.getStatus() == UserStatus.ACTIVE)
                .filter(user -> !tokens.issuedRecently(user, TokenPurpose.PASSWORD_RESET, RESEND_COOLDOWN))
                .ifPresent(user -> {
                    String token = tokens.issue(user, TokenPurpose.PASSWORD_RESET, RESET_TTL);
                    mail.sendPasswordReset(user.getName(), user.getEmail(), token);
                });
    }

    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        AccountToken token = tokens.consume(request.token(), TokenPurpose.PASSWORD_RESET);
        UserAccount user = token.getUser();
        user.changePasswordHash(passwordEncoder.encode(request.newPassword()));
        revokeSessions(user.getEmail());
        mail.sendPasswordChanged(user.getName(), user.getEmail());
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        UserAccount user = users.findById(userId).orElseThrow();
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD",
                    "A senha atual esta incorreta.");
        }
        user.changePasswordHash(passwordEncoder.encode(request.newPassword()));
        mail.sendPasswordChanged(user.getName(), user.getEmail());
    }

    @Transactional(readOnly = true)
    public UserAccount getById(Long userId) {
        return users.findById(userId).orElseThrow(() -> new ApiException(
                HttpStatus.UNAUTHORIZED, "NOT_AUTHENTICATED", "Sessao invalida. Entre novamente."));
    }

    private void revokeSessions(String email) {
        FindByIndexNameSessionRepository<? extends Session> repository = sessionRepository.getIfAvailable();
        if (repository != null) {
            repository.findByPrincipalName(email).keySet().forEach(repository::deleteById);
        }
    }

    static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
