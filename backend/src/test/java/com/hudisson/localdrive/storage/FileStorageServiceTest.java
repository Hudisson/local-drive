package com.hudisson.localdrive.storage;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.storage.FileStorageService.StoredFile;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

// Testes do armazenamento físico, usando uma pasta
// temporária que o JUnit cria e apaga sozinho.
class FileStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void gravaLeEApagaConteudo() throws Exception {
        FileStorageService storage = new FileStorageService(tempDir.toString());
        byte[] conteudo = "conteudo de teste".getBytes(StandardCharsets.UTF_8);

        StoredFile stored = storage.store(
                storage.newStorageKey(), new ByteArrayInputStream(conteudo));

        assertEquals(conteudo.length, stored.sizeBytes());
        try (InputStream input = storage.open(stored.storageKey())) {
            assertArrayEquals(conteudo, input.readAllBytes());
        }

        storage.delete(stored.storageKey());
        ApiException erro = assertThrows(ApiException.class,
                () -> storage.open(stored.storageKey()));
        assertEquals("FILE_CONTENT_NOT_FOUND", erro.getCode());
    }

    @Test
    void calculaChecksumSha256DoConteudo() {
        FileStorageService storage = new FileStorageService(tempDir.toString());

        StoredFile stored = storage.store(storage.newStorageKey(),
                new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8)));

        // SHA-256 conhecido do texto "abc".
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                stored.checksumSha256());
    }

    @Test
    void recusaChaveQueTentaSairDaPastaRaiz() {
        FileStorageService storage = new FileStorageService(tempDir.toString());

        ApiException erro = assertThrows(ApiException.class,
                () -> storage.open("../fora-da-pasta"));

        assertEquals("INVALID_STORAGE_KEY", erro.getCode());
    }
}