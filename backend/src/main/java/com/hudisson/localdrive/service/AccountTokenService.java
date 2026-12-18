package com.hudisson.localdrive.service;

import com.hudisson.localdrive.entity.AccountToken;
import com.hudisson.localdrive.entity.TokenPurpose;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.AccountTokenRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountTokenService {

    private final AccountTokenRepository tokens;
    private final SecureRandom secureRandom = new SecureRandom();

    public AccountTokenService(AccountTokenRepository tokens) {
        this.tokens = tokens;
    }

    @Transactional
    public String issue(UserAccount user, TokenPurpose purpose, Duration ttl) {
        tokens.invalidatePending(user, purpose, Instant.now());
        byte[] bytes = new byte[32];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.save(new AccountToken(user, purpose, hash(rawToken), Instant.now().plus(ttl)));
        return rawToken;
    }

    @Transactional
    public AccountToken consume(String rawToken, TokenPurpose purpose) {
        AccountToken token = tokens.findByTokenHashAndPurpose(hash(rawToken), purpose)
                .filter(AccountToken::isUsable)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_TOKEN",
                        "O link e invalido ou expirou. Solicite um novo."));
        token.markUsed();
        return token;
    }

    @Transactional(readOnly = true)
    public boolean issuedRecently(UserAccount user, TokenPurpose purpose, Duration cooldown) {
        return tokens.findFirstByUserAndPurposeOrderByCreatedAtDesc(user, purpose)
                .map(token -> token.getCreatedAt().plus(cooldown).isAfter(Instant.now()))
                .orElse(false);
    }

    static String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 nao disponivel.", ex);
        }
    }
}
