package com.hudisson.localdrive.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.DriveItemStatus;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import com.hudisson.localdrive.storage.FileStorageService;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

// Testes do upload: caminho feliz terminando READY e
// recusa de arquivo vazio antes de qualquer gravação.
class FileUploadServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void uploadTerminaProntoComTamanhoReal() throws Exception {
        DriveItemRepository items = mock(DriveItemRepository.class);
        DriveItemService drive = mock(DriveItemService.class);
        QuotaService quota = mock(QuotaService.class);
        FileStorageService storage = new FileStorageService(tempDir.toString());

        UserAccount owner = owner(1L);
        when(quota.lockOwnerAndEnsureCanUpload(eq(1L), eq(3L))).thenReturn(owner);
        when(drive.requireUploadParent(owner, null)).thenReturn(null);
        when(drive.freeUploadName(owner, null, "nota.txt")).thenReturn("nota.txt");

        // O saveAndFlush de mentira guarda o item e finge que
        // o banco gerou o id 10.
        AtomicReference<DriveItem> saved = new AtomicReference<>();
        when(items.saveAndFlush(any(DriveItem.class))).thenAnswer(invocation -> {
            DriveItem item = invocation.getArgument(0);
            setId(item, 10L);
            saved.set(item);
            return item;
        });
        when(items.findByIdAndOwnerId(10L, 1L))
                .thenAnswer(invocation -> Optional.of(saved.get()));

        FileUploadService uploads = new FileUploadService(
                items, drive, quota, storage, transactionManager(), 104857600);
        MockMultipartFile file = new MockMultipartFile(
                "file", "nota.txt", "text/plain",
                "abc".getBytes(StandardCharsets.UTF_8));

        DriveItem result = uploads.upload(1L, null, file);

        assertEquals(DriveItemStatus.READY, result.getStatus());
        assertEquals(3L, result.getSizeBytes());
        assertEquals("nota.txt", result.getName());
    }

    @Test
    void recusaArquivoVazio() {
        FileUploadService uploads = new FileUploadService(
                mock(DriveItemRepository.class),
                mock(DriveItemService.class),
                mock(QuotaService.class),
                new FileStorageService(tempDir.toString()),
                transactionManager(),
                104857600);
        MockMultipartFile file = new MockMultipartFile(
                "file", "vazio.txt", "text/plain", new byte[0]);

        ApiException erro = assertThrows(ApiException.class,
                () -> uploads.upload(1L, null, file));

        assertEquals("EMPTY_FILE", erro.getCode());
    }

    // Gerenciador de transação de mentira: aceita abrir e
    // fechar transações sem banco de verdade por trás.
    private PlatformTransactionManager transactionManager() {
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        return manager;
    }

    private UserAccount owner(Long id) throws Exception {
        UserAccount owner = new UserAccount(
                "Hudisson", "hudisson@local.com", "hash", 5368709120L);
        Field field = UserAccount.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(owner, id);
        return owner;
    }

    private void setId(DriveItem item, Long id) throws Exception {
        Field field = DriveItem.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(item, id);
    }
}