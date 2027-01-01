package com.hudisson.localdrive.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import com.hudisson.localdrive.service.FolderZipUploadService.UploadSummary;
import com.hudisson.localdrive.storage.FileStorageService;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

// Testes do upload de pasta em ZIP: estrutura recriada,
// Zip Slip recusado e ZIP aninhado tratado como arquivo.
class FolderZipUploadServiceTest {

    @TempDir
    Path storageRoot;

    private final DriveItemRepository items = mock(DriveItemRepository.class);
    private final DriveItemService drive = mock(DriveItemService.class);
    private final QuotaService quota = mock(QuotaService.class);

    private FolderZipUploadService service() {
        return new FolderZipUploadService(
                items, drive, quota,
                new FileStorageService(storageRoot.toString()),
                fakeTransactionManager(), 104857600L);
    }

    @Test
    void recriaEstruturaDoZip() throws Exception {
        UserAccount owner = owner(1L);
        prepareMocks(owner);

        byte[] zip = zipOf(Map.of(
                "Projeto/leia-me.txt", "ola",
                "Projeto/docs/guia.txt", "documento"));

        UploadSummary summary = service().upload(owner, null, zipFile(zip));

        assertEquals(2, summary.foldersCreated());
        assertEquals(2, summary.filesCreated());
        assertEquals(12, summary.totalBytes());
    }

    @Test
    void recusaZipSlip() throws Exception {
        UserAccount owner = owner(1L);
        prepareMocks(owner);

        byte[] zip = zipOf(Map.of("../evil.txt", "x"));

        ApiException erro = assertThrows(ApiException.class,
                () -> service().upload(owner, null, zipFile(zip)));

        assertEquals("INVALID_ZIP", erro.getCode());
    }

    @Test
    void zipDentroDeZipEhArquivoComum() throws Exception {
        UserAccount owner = owner(1L);
        prepareMocks(owner);

        byte[] innerZip = zipOf(Map.of("../evil.txt", "x"));
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zipOutput = new ZipOutputStream(output)) {
            zipOutput.putNextEntry(new ZipEntry("Pasta/interno.zip"));
            zipOutput.write(innerZip);
            zipOutput.closeEntry();
            zipOutput.putNextEntry(new ZipEntry("Pasta/texto.txt"));
            zipOutput.write("ola".getBytes(StandardCharsets.UTF_8));
            zipOutput.closeEntry();
        }

        UploadSummary summary = service().upload(owner, null, zipFile(output.toByteArray()));

        assertEquals(1, summary.foldersCreated());
        assertEquals(2, summary.filesCreated());
    }

    // ------------------------------------------------------------
    // Ajudantes
    // ------------------------------------------------------------

    private void prepareMocks(UserAccount owner) throws Exception {
        when(quota.lockOwnerAndEnsureCanUpload(anyLong(), anyLong())).thenReturn(owner);
        when(drive.requireUploadParent(any(), any())).thenReturn(null);
        when(drive.freeUploadName(any(), any(), anyString()))
                .thenAnswer(invocation -> invocation.getArgument(2));
        when(items.findRootItems(anyLong())).thenReturn(List.of());
        when(items.findFolderItems(anyLong(), anyLong())).thenReturn(List.of());

        AtomicLong nextId = new AtomicLong(100);
        when(items.saveAndFlush(any(DriveItem.class))).thenAnswer(invocation -> {
            DriveItem item = invocation.getArgument(0);
            if (item.getId() == null) {
                setId(item, nextId.incrementAndGet());
            }
            return item;
        });
    }

    private byte[] zipOf(Map<String, String> entries) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zipOutput = new ZipOutputStream(output)) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                zipOutput.putNextEntry(new ZipEntry(entry.getKey()));
                zipOutput.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zipOutput.closeEntry();
            }
        }
        return output.toByteArray();
    }

    private MockMultipartFile zipFile(byte[] content) {
        return new MockMultipartFile("file", "pasta.zip", "application/zip", content);
    }

    private UserAccount owner(Long id) throws Exception {
        UserAccount owner = new UserAccount(
                "Hudisson", "hudisson@local.com", "hash", 5368709120L);
        owner.confirmEmail();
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

    private PlatformTransactionManager fakeTransactionManager() {
        return new PlatformTransactionManager() {
            @Override
            public TransactionStatus getTransaction(TransactionDefinition definition) {
                return new SimpleTransactionStatus();
            }

            @Override
            public void commit(TransactionStatus status) {
            }

            @Override
            public void rollback(TransactionStatus status) {
            }
        };
    }
}