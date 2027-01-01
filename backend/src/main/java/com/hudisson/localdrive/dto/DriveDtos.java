package com.hudisson.localdrive.dto;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.DriveItemStatus;
import com.hudisson.localdrive.entity.DriveItemType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;

// Papelzinhos de entrada e saída dos itens do drive.
//
// A entidade DriveItem nunca sai direto pela API: ela guarda
// segredos de bastidor, como a storageKey, que é o nome do
// arquivo físico no disco. O DTO de resposta escolhe, campo
// a campo, o que o frontend pode ver.
public final class DriveDtos {

        // Classe só de agrupamento: ninguém cria objeto dela.
        private DriveDtos() {
        }

        // Pedido de criação de pasta.
        // parentId NULL ou ausente = criar na raiz.
        // @NotBlank recusa nome vazio ou só com espaços, e
        // @Size limita o tamanho antes de chegar ao serviço.
        public record CreateFolderRequest(
                        Long parentId,
                        @NotBlank(message = "Informe o nome da pasta.") @Size(max = 255, message = "O nome pode ter no máximo 255 caracteres.") String name) {
        }

        // Pedido de renomeação de um item.
        public record RenameItemRequest(
                        @NotBlank(message = "Informe o novo nome.") @Size(max = 255, message = "O nome pode ter no máximo 255 caracteres.") String name) {
        }

        // Pedido de movimentação de um item.
        // newParentId NULL ou ausente = mover para a raiz.
        // Não há validação aqui: NULL é um destino
        // legítimo, então o record aceita qualquer valor e quem
        // valida o destino é o serviço.
        public record MoveItemRequest(
                        Long newParentId) {
        }

        // Resposta com os dados públicos de um item.
        // Ficam de fora, de propósito: storageKey, checksum e dono.
        public record ItemResponse(
                        Long id,
                        Long parentId,
                        DriveItemType type,
                        String name,
                        String mimeType,
                        Long sizeBytes,
                        DriveItemStatus status,
                        Instant deletedAt,
                        Instant createdAt,
                        Instant updatedAt) {

                // Monta a resposta a partir da entidade.
                // parentId sai NULL quando o item está na raiz.
                public static ItemResponse from(DriveItem item) {
                        return new ItemResponse(
                                        item.getId(),
                                        item.getParent() == null ? null : item.getParent().getId(),
                                        item.getType(),
                                        item.getName(),
                                        item.getMimeType(),
                                        item.getSizeBytes(),
                                        item.getStatus(),
                                        item.getDeletedAt(),
                                        item.getCreatedAt(),
                                        item.getUpdatedAt());
                }
        }

        // Resposta com o uso da quota do usuário, em bytes.
        public record UsageResponse(
                        long quotaBytes,
                        long usedBytes,
                        long freeBytes) {
        }

        // Resposta do upload de pasta em ZIP: quantas pastas
        // foram criadas, quantos arquivos entraram e o tamanho
        // total descompactado.
        public record FolderZipUploadResponse(
                int foldersCreated,
                int filesCreated,
                long totalBytes) {
        }
}