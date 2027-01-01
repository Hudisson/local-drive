package com.hudisson.localdrive.dto;

import com.hudisson.localdrive.entity.ShareLink;
import java.time.Instant;

// Papelzinhos de saída do link público.
//
// Repare que nenhum deles carrega o token nem o hash:
// a URL completa só aparece na resposta da criação.
public final class ShareLinkDtos {

    private ShareLinkDtos() {
    }

    // Resposta da criação ou da troca do link.
    // É a única vez em que a URL completa é mostrada.
    public record CreatedShareLinkResponse(
            String url,
            Instant createdAt) {
    }

    // Estado atual do compartilhamento de um arquivo,
    // sem revelar a URL.
    public record ShareLinkStatusResponse(
            boolean active,
            Instant createdAt,
            long downloadCount,
            Instant lastAccessedAt) {

        public static ShareLinkStatusResponse from(ShareLink link) {
            return new ShareLinkStatusResponse(
                    link.isActive(),
                    link.getCreatedAt(),
                    link.getDownloadCount(),
                    link.getLastAccessedAt());
        }

        public static ShareLinkStatusResponse inactive() {
            return new ShareLinkStatusResponse(false, null, 0, null);
        }
    }

    // Metadados mínimos que o visitante pode ver.
    // Sem dono, sem pasta, sem chave de armazenamento.
    public record PublicFileResponse(
            String name,
            String mimeType,
            Long sizeBytes) {

        public static PublicFileResponse from(
                com.hudisson.localdrive.entity.DriveItem file) {
            return new PublicFileResponse(
                    file.getName(), file.getMimeType(), file.getSizeBytes());
        }
    }
}