package com.hudisson.localdrive.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import com.hudisson.localdrive.service.FileContentService.DownloadContent;
import com.hudisson.localdrive.storage.FileStorageService;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

// Testes de download e exclusão definitiva.
class FileContentServiceTest {

    private final DriveItemRepository items = mock(DriveItemRepository.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final FileContentService contents =
            new FileContentService(items, storage, transactionManager());

    @Test
    void baixaArquivoProntoDoDono() throws Exception {
        UserAccount owner = owner(1L);
        DriveItem file = DriveItem.newFileUploading(
                owner, null, "nota.txt", "chave-1", "text/plain");
        setId(file, 10L);
        file.markReady(3L, "checksum");
        when(items.findByIdAndOwnerId(10L, 1L)).thenReturn(Optional.of(file));
        when(storage.open("chave-1")).thenReturn(
                new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8)));

        DownloadContent download = contents.download(1L, 10L);

        assertEquals("nota.txt", download.name());
        assertEquals(3L, download.sizeBytes());
        assertEquals("abc", new String(
                download.content().readAllBytes(), StandardCharsets.UTF_8));
    }

    @Test
    void naoBaixaArquivoQueEstaNaLixeira() throws Exception {
        UserAccount owner = owner(1L);
        DriveItem file = DriveItem.newFileUploading(
                owner, null, "nota.txt", "chave-1", "text/plain");
        setId(file, 10L);
        file.markReady(3L, "checksum");
        file.moveToTrash();
        when(items.findByIdAndOwnerId(10L, 1L)).thenReturn(Optional.of(file));

        ApiException erro = assertThrows(ApiException.class,
                () -> contents.download(1L, 10L));

        assertEquals("ITEM_NOT_FOUND", erro.getCode());
    }

    @Test
    void exclusaoDefinitivaDePastaApagaFilhosAntesDoPai() throws Exception {
        UserAccount owner = owner(1L);
        DriveItem folder = DriveItem.newFolder(owner, null, "Documentos");
        setId(folder, 1L);
        DriveItem file = DriveItem.newFileUploading(
                owner, folder, "nota.txt", "chave-1", "text/plain");
        setId(file, 2L);
        file.markReady(3L, "checksum");
        folder.moveToTrash();
        file.moveToTrash();

        when(items.findByIdAndOwnerId(1L, 1L)).thenReturn(Optional.of(folder));
        when(items.findByOwnerIdAndParentId(1L, 1L)).thenReturn(List.of(file));

        contents.deletePermanently(1L, 1L);

        verify(storage).delete("chave-1");
        // A ordem importa: filho primeiro, pasta depois,
        // por causa da chave estrangeira no banco.
        InOrder ordem = inOrder(items);
        ordem.verify(items).deleteById(2L);
        ordem.verify(items).deleteById(1L);
    }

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