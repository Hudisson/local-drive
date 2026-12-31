package com.hudisson.localdrive.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import com.hudisson.localdrive.repository.UserAccountRepository;
import java.lang.reflect.Field;
import java.util.Optional;
import org.junit.jupiter.api.Test;

// Testes da quota: cálculo de uso e recusa quando o
// arquivo não cabe no espaço livre.
class QuotaServiceTest {

    private final DriveItemRepository items = mock(DriveItemRepository.class);
    private final UserAccountRepository users = mock(UserAccountRepository.class);
    private final QuotaService quota = new QuotaService(items, users);

    @Test
    void calculaUsoELivre() throws Exception {
        UserAccount owner = owner(1L, 1000);
        when(items.sumFileBytesByOwnerId(1L)).thenReturn(250L);

        QuotaService.Usage usage = quota.usage(owner);

        assertEquals(1000, usage.quotaBytes());
        assertEquals(250, usage.usedBytes());
        assertEquals(750, usage.freeBytes());
    }

    @Test
    void recusaUploadMaiorQueEspacoLivre() throws Exception {
        UserAccount owner = owner(1L, 1000);
        when(users.findByIdForUpdate(1L)).thenReturn(Optional.of(owner));
        when(items.sumFileBytesByOwnerId(1L)).thenReturn(900L);

        ApiException erro = assertThrows(ApiException.class,
                () -> quota.lockOwnerAndEnsureCanUpload(1L, 200));

        assertEquals("QUOTA_EXCEEDED", erro.getCode());
    }

    // Cria um usuário de teste com id preenchido por reflexão,
    // porque em produção quem gera o id é o banco.
    private UserAccount owner(Long id, long quotaBytes) throws Exception {
        UserAccount owner = new UserAccount(
                "Hudisson", "hudisson@local.com", "hash", quotaBytes);
        Field field = UserAccount.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(owner, id);
        return owner;
    }
}