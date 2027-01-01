package com.hudisson.localdrive.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import com.hudisson.localdrive.service.FolderZipService.PreparedZip;
import com.hudisson.localdrive.storage.FileStorageService;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

// Testes do download de pasta em ZIP: estrutura preservada,
// lixeira fora e recusa de baixar arquivo como pasta.
class FolderZipServiceTest {

    private final DriveItemRepository items = mock(DriveItemRepository.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final FolderZipService folderZip =
            new FolderZipService(items, storage, fakeTransactionManager());

    @Test
    void montaZipComEstruturaEForaDaLixeira() throws Exception {
        UserAccount owner = owner(1L);
        DriveItem arquivos = folder(owner, null, "Arquivos", 1L);
        DriveItem contratos = folder(owner, arquivos, "Contratos", 2L);
        DriveItem nota = readyFile(owner, contratos, "nota.txt", "chave-1", 3L);
        DriveItem excluido = readyFile(owner, arquivos, "velho.txt", "chave-2", 4L);
        excluido.moveToTrash();

        when(items.findByIdAndOwnerId(1L, 1L)).thenReturn(Optional.of(arquivos));
        when(items.findByOwnerIdAndParentId(1L, 1L))
                .thenReturn(List.of(contratos, excluido));
        when(items.findByOwnerIdAndParentId(1L, 2L)).thenReturn(List.of(nota));
        when(storage.open("chave-1")).thenReturn(
                new ByteArrayInputStream("ola".getBytes(StandardCharsets.UTF_8)));

        PreparedZip zip = folderZip.prepare(1L, 1L);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        folderZip.write(zip, output);

        List<String> names = new ArrayList<>();
        String content = null;
        try (ZipInputStream zipInput = new ZipInputStream(
                new ByteArrayInputStream(output.toByteArray()))) {
            ZipEntry entry;
            while ((entry = zipInput.getNextEntry()) != null) {
                names.add(entry.getName());
                if (entry.getName().endsWith("nota.txt")) {
                    content = new String(zipInput.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }

        assertEquals(List.of(
                "Arquivos/",
                "Arquivos/Contratos/",
                "Arquivos/Contratos/nota.txt"), names);
        assertEquals("ola", content);
        assertTrue(names.stream().noneMatch(name -> name.contains("velho")));
    }

    @Test
    void recusaBaixarArquivoComoPasta() throws Exception {
        UserAccount owner = owner(1L);
        DriveItem file = readyFile(owner, null, "nota.txt", "chave-1", 4L);
        when(items.findByIdAndOwnerId(4L, 1L)).thenReturn(Optional.of(file));

        ApiException erro = assertThrows(ApiException.class,
                () -> folderZip.prepare(1L, 4L));

        assertEquals("NOT_A_FOLDER", erro.getCode());
    }

    // ------------------------------------------------------------
    // Ajudantes
    // ------------------------------------------------------------

    private UserAccount owner(Long id) throws Exception {
        UserAccount owner = new UserAccount(
                "Hudisson", "hudisson@local.com", "hash", 5368709120L);
        owner.confirmEmail();
        Field field = UserAccount.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(owner, id);
        return owner;
    }

    private DriveItem folder(UserAccount owner, DriveItem parent,
                             String name, Long id) throws Exception {
        DriveItem folder = DriveItem.newFolder(owner, parent, name);
        setId(folder, id);
        return folder;
    }

    private DriveItem readyFile(UserAccount owner, DriveItem parent,
                                String name, String storageKey, Long id) throws Exception {
        DriveItem file = DriveItem.newFileUploading(
                owner, parent, name, storageKey, "text/plain");
        setId(file, id);
        file.markReady(3L, "checksum");
        return file;
    }

    private void setId(DriveItem item, Long id) throws Exception {
        Field field = DriveItem.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(item, id);
    }

    // Gerenciador de transação de mentira: os testes não
    // usam banco, então a transação só executa o código.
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