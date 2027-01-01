package com.hudisson.localdrive.service;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.DriveItemStatus;
import com.hudisson.localdrive.entity.ShareLink;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import com.hudisson.localdrive.repository.ShareLinkRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.hudisson.localdrive.entity.UserStatus;
import com.hudisson.localdrive.service.FileContentService.DownloadContent;
import com.hudisson.localdrive.storage.FileStorageService;
import java.io.InputStream;

// Regras de negócio do link público de compartilhamento.
//
// O token tem 32 bytes aleatórios e só o hash SHA-256 dele
// é gravado. A URL completa existe apenas na resposta da
// criação: depois disso, nem o sistema consegue mostrá-la
// de novo. Perdeu o link, gera outro, e gerar outro revoga
// o anterior.
@Service
@Transactional
public class ShareLinkService {

    // Resultado da criação: o link gravado e a URL completa,
    // que só existe neste momento.
    public record CreatedLink(ShareLink link, String url) {
    }

    private final DriveItemRepository items;
    private final ShareLinkRepository links;
    private final SecureRandom random = new SecureRandom();
    private final String baseUrl;
    private final FileStorageService storage;

    public ShareLinkService(DriveItemRepository items,
            ShareLinkRepository links,
            FileStorageService storage,
            @Value("${app.base-url:http://localhost:8080}") String baseUrl) {
        this.items = items;
        this.links = links;
        this.storage = storage;
        this.baseUrl = baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1)
                : baseUrl;
    }

    // Cria o link público de um arquivo.
    // Se já existir link ativo, recusa com 409: para trocar,
    // o caminho é o rotate, que revoga o atual e cria outro.
    public CreatedLink create(UserAccount owner, Long fileId) {
        DriveItem file = requireShareableFile(owner, fileId);

        if (links.findByFileIdAndRevokedAtIsNull(fileId).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "SHARE_LINK_ALREADY_EXISTS",
                    "Este arquivo já tem um link ativo. Gere um novo link para substituir o atual.");
        }

        return createLink(file);
    }

    // Gera um link novo, revogando o ativo anterior.
    // É a ação de "perdi o link" ou "quero invalidar o atual".
    public CreatedLink rotate(UserAccount owner, Long fileId) {
        DriveItem file = requireShareableFile(owner, fileId);

        links.findByFileIdAndRevokedAtIsNull(fileId).ifPresent(active -> {
            active.revoke();
            // O flush grava a revogação antes de criar o novo,
            // para a coluna gerada liberar o lugar no índice
            // único de link ativo.
            links.saveAndFlush(active);
        });

        return createLink(file);
    }

    // Consulta o estado do link ativo, sem revelar a URL.
    // Retorna vazio quando o arquivo não tem link ativo.
    @Transactional(readOnly = true)
    public Optional<ShareLink> status(UserAccount owner, Long fileId) {
        requireOwnedItem(owner, fileId);
        return links.findByFileIdAndRevokedAtIsNull(fileId);
    }

    // Revoga o link ativo do arquivo. O acesso público para
    // imediatamente, mas o registro fica para auditoria.
    public void revoke(UserAccount owner, Long fileId) {
        requireOwnedItem(owner, fileId);

        ShareLink active = links.findByFileIdAndRevokedAtIsNull(fileId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "SHARE_LINK_NOT_FOUND",
                        "Este arquivo não tem link ativo para revogar."));
        active.revoke();
    }

    // ------------------------------------------------------------
    // Acesso público, sem login
    // ------------------------------------------------------------

    // Metadados mínimos do arquivo compartilhado, para uma
    // futura tela mostrar nome, tipo e tamanho antes do
    // download. Nada do dono é exposto.
    @Transactional(readOnly = true)
    public DriveItem publicFile(String token) {
        return requirePublicLink(token).getFile();
    }

    // Baixa o arquivo pelo link público e registra o acesso.
    // A contagem é registrada no início do download.
    public DownloadContent download(String token) {
        ShareLink link = requirePublicLink(token);
        DriveItem file = link.getFile();

        link.registerDownload();

        InputStream content = storage.open(file.getStorageKey());
        String mimeType = file.getMimeType() == null
                ? "application/octet-stream"
                : file.getMimeType();
        long sizeBytes = file.getSizeBytes() == null ? 0 : file.getSizeBytes();
        return new DownloadContent(file.getName(), mimeType, sizeBytes, content);
    }

    // ------------------------------------------------------------
    // Ajudantes internos
    // ------------------------------------------------------------

    // Gera o token, grava só o hash e monta a URL completa.
    private CreatedLink createLink(DriveItem file) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        ShareLink link = links.save(new ShareLink(file, sha256Hex(token)));
        String url = baseUrl + "/api/public/share/" + token + "/download";
        return new CreatedLink(link, url);
    }

    // Busca um arquivo que pode ser compartilhado:
    // do usuário, fora da lixeira, arquivo de verdade
    // e pronto para uso.
    private DriveItem requireShareableFile(UserAccount owner, Long fileId) {
        DriveItem item = requireOwnedItem(owner, fileId);

        if (item.isTrashed()) {
            throw itemNotFound();
        }
        if (!item.isFile()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "NOT_A_FILE",
                    "Somente arquivos podem ser compartilhados por link.");
        }
        if (item.getStatus() != DriveItemStatus.READY) {
            throw new ApiException(HttpStatus.CONFLICT,
                    "FILE_NOT_READY",
                    "O arquivo ainda não está pronto para compartilhamento.");
        }
        return item;
    }

    // Busca um item do usuário ou devolve erro 404.
    // Item de outro usuário também cai aqui.
    private DriveItem requireOwnedItem(UserAccount owner, Long itemId) {
        return items.findByIdAndOwnerId(itemId, owner.getId())
                .orElseThrow(this::itemNotFound);
    }

    // Hash SHA-256 em hexadecimal, o mesmo formato gravado
    // na coluna token_hash.
    private String sha256Hex(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 não disponível nesta JVM.", e);
        }
    }

    private ApiException itemNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND,
                "ITEM_NOT_FOUND", "Item não encontrado.");
    }

    // Encontra um link público utilizável a partir do token.
    //
    // Todas as recusas devolvem o mesmo 404 genérico: token
    // inexistente, link revogado ou expirado, arquivo na
    // lixeira, arquivo não pronto ou conta do dono inativa.
    // Quem está de fora não descobre qual foi o motivo.
    private ShareLink requirePublicLink(String token) {
        if (token == null || token.isBlank()) {
            throw shareLinkNotFound();
        }

        ShareLink link = links.findByTokenHash(sha256Hex(token.trim()))
                .orElseThrow(this::shareLinkNotFound);

        DriveItem file = link.getFile();
        boolean usable = link.isActive()
                && file.isFile()
                && !file.isTrashed()
                && file.getStatus() == DriveItemStatus.READY
                && file.getOwner().getStatus() == UserStatus.ACTIVE;

        if (!usable) {
            throw shareLinkNotFound();
        }
        return link;
    }

    private ApiException shareLinkNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND,
                "SHARE_LINK_NOT_FOUND",
                "Link não encontrado ou não está mais disponível.");
    }
}