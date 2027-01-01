package com.hudisson.localdrive.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.ShareLink;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import com.hudisson.localdrive.repository.ShareLinkRepository;
import com.hudisson.localdrive.service.FileContentService.DownloadContent;
import com.hudisson.localdrive.service.ShareLinkService.CreatedLink;
import com.hudisson.localdrive.storage.FileStorageService;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

// Testes do link público: criação com hash, um link ativo
// por arquivo, rotação, revogação e acesso do visitante.
class ShareLinkServiceTest {

    private final DriveItemRepository items = mock(DriveItemRepository.class);
    private final ShareLinkRepository links = mock(ShareLinkRepository.class);
    private final FileStorageService storage = mock(FileStorageService.class);
    private final ShareLinkService shareLinks =
            new ShareLinkService(items, links, storage, "http://localhost:8080");

    @Test
    void criaLinkGravandoSomenteOHashDoToken() throws Exception {
        UserAccount owner = owner(1L);
        DriveItem file = readyFile(owner, 4L);
        when(items.findByIdAndOwnerId(4L, 1L)).thenReturn(Optional.of(file));
        when(links.findByFileIdAndRevokedAtIsNull(4L)).thenReturn(Optional.empty());

        AtomicReference<ShareLink> saved = new AtomicReference<>();
        when(links.save(any(ShareLink.class))).thenAnswer(invocation -> {
            ShareLink link = invocation.getArgument(0);
            saved.set(link);
            return link;
        });

        CreatedLink created = shareLinks.create(owner, 4L);

        String token = tokenFromUrl(created.url());
        assertTrue(created.url().startsWith("http://localhost:8080/api/public/share/"));
        // O banco guarda o hash, nunca o token em texto puro.
        assertNotEquals(token, saved.get().getTokenHash());
        assertEquals(sha256Hex(token), saved.get().getTokenHash());
    }

    @Test
    void recusaSegundoLinkAtivoParaOMesmoArquivo() throws Exception {
        UserAccount owner = owner(1L);
        DriveItem file = readyFile(owner, 4L);
        when(items.findByIdAndOwnerId(4L, 1L)).thenReturn(Optional.of(file));
        when(links.findByFileIdAndRevokedAtIsNull(4L))
                .thenReturn(Optional.of(new ShareLink(file, "hash-existente")));

        ApiException erro = assertThrows(ApiException.class,
                () -> shareLinks.create(owner, 4L));

        assertEquals("SHARE_LINK_ALREADY_EXISTS", erro.getCode());
    }

    @Test
    void recusaCompartilharPasta() throws Exception {
        UserAccount owner = owner(1L);
        DriveItem folder = DriveItem.newFolder(owner, null, "Documentos");
        setId(folder, 1L);
        when(items.findByIdAndOwnerId(1L, 1L)).thenReturn(Optional.of(folder));

        ApiException erro = assertThrows(ApiException.class,
                () -> shareLinks.create(owner, 1L));

        assertEquals("NOT_A_FILE", erro.getCode());
    }

    @Test
    void rotacaoRevogaLinkAnteriorECriaNovo() throws Exception {
        UserAccount owner = owner(1L);
        DriveItem file = readyFile(owner, 4L);
        ShareLink anterior = new ShareLink(file, "hash-anterior");
        when(items.findByIdAndOwnerId(4L, 1L)).thenReturn(Optional.of(file));
        when(links.findByFileIdAndRevokedAtIsNull(4L)).thenReturn(Optional.of(anterior));
        when(links.save(any(ShareLink.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        CreatedLink created = shareLinks.rotate(owner, 4L);

        assertTrue(anterior.isRevoked());
        assertNotEquals("hash-anterior", created.link().getTokenHash());
    }

    @Test
    void downloadPublicoRegistraContagem() throws Exception {
        UserAccount owner = owner(1L);
        DriveItem file = readyFile(owner, 4L);
        ShareLink link = new ShareLink(file, sha256Hex("token-valido"));
        when(links.findByTokenHash(sha256Hex("token-valido")))
                .thenReturn(Optional.of(link));
        when(storage.open("chave-1")).thenReturn(
                new ByteArrayInputStream("abc".getBytes(StandardCharsets.UTF_8)));

        DownloadContent download = shareLinks.download("token-valido");

        assertEquals("nota.txt", download.name());
        assertEquals(1, link.getDownloadCount());
    }

    @Test
    void linkRevogadoNaoBaixa() throws Exception {
        UserAccount owner = owner(1L);
        DriveItem file = readyFile(owner, 4L);
        ShareLink link = new ShareLink(file, sha256Hex("token-revogado"));
        link.revoke();
        when(links.findByTokenHash(sha256Hex("token-revogado")))
                .thenReturn(Optional.of(link));

        ApiException erro = assertThrows(ApiException.class,
                () -> shareLinks.download("token-revogado"));

        assertEquals("SHARE_LINK_NOT_FOUND", erro.getCode());
    }

    @Test
    void arquivoNaLixeiraSuspendeOLink() throws Exception {
        UserAccount owner = owner(1L);
        DriveItem file = readyFile(owner, 4L);
        file.moveToTrash();
        ShareLink link = new ShareLink(file, sha256Hex("token-valido"));
        when(links.findByTokenHash(sha256Hex("token-valido")))
                .thenReturn(Optional.of(link));

        ApiException erro = assertThrows(ApiException.class,
                () -> shareLinks.download("token-valido"));

        assertEquals("SHARE_LINK_NOT_FOUND", erro.getCode());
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

    private DriveItem readyFile(UserAccount owner, Long id) throws Exception {
        DriveItem file = DriveItem.newFileUploading(
                owner, null, "nota.txt", "chave-1", "text/plain");
        setId(file, id);
        file.markReady(3L, "checksum");
        return file;
    }

    private void setId(DriveItem item, Long id) throws Exception {
        Field field = DriveItem.class.getDeclaredField("id");
        field.setAccessible(true);
        field.set(item, id);
    }

    private String tokenFromUrl(String url) {
        String prefix = "http://localhost:8080/api/public/share/";
        String suffix = "/download";
        return url.substring(prefix.length(), url.length() - suffix.length());
    }

    private String sha256Hex(String token) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(hash);
    }
}