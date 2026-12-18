package com.hudisson.localdrive.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AccountTokenServiceTest {

    @Test
    void hashDeveSerSha256EmHexadecimal() {
        String hash = AccountTokenService.hash("token-de-teste");
        assertThat(hash).hasSize(64).matches("[0-9a-f]{64}");
        assertThat(AccountTokenService.hash("token-de-teste")).isEqualTo(hash);
        assertThat(AccountTokenService.hash("outro-token")).isNotEqualTo(hash);
    }
}
