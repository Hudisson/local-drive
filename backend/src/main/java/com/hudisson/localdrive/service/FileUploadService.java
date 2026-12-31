package com.hudisson.localdrive.service;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import com.hudisson.localdrive.storage.FileStorageService;
import com.hudisson.localdrive.storage.FileStorageService.StoredFile;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

// Regra de negócio do upload de um arquivo.
//
// O envio acontece em três tempos:
// 1. Preparação, numa transação curta: trava o usuário,
//    confere a quota, valida a pasta, escolhe um nome livre
//    e cria o item UPLOADING com o tamanho reservado.
// 2. Gravação, fora de transação: o conteúdo vai para o
//    disco em fluxo. Transação de banco não fica aberta
//    esperando arquivo chegar.
// 3. Finalização, noutra transação curta: o item vira
//    READY com o tamanho real e o checksum.
//
// Se algo falhar, o conteúdo parcial é apagado do disco e
// o item UPLOADING é removido, liberando a reserva.
@Service
public class FileUploadService {

    private final DriveItemRepository items;
    private final DriveItemService drive;
    private final QuotaService quota;
    private final FileStorageService storage;
    private final TransactionTemplate transactions;
    private final long maxFileSizeBytes;

    public FileUploadService(DriveItemRepository items,
                             DriveItemService drive,
                             QuotaService quota,
                             FileStorageService storage,
                             PlatformTransactionManager transactionManager,
                             @Value("${app.upload.max-file-size-bytes:104857600}")
                             long maxFileSizeBytes) {
        this.items = items;
        this.drive = drive;
        this.quota = quota;
        this.storage = storage;
        // TransactionTemplate permite abrir transações curtas
        // em pontos exatos do método, em vez de uma transação
        // única cobrindo também a gravação no disco.
        this.transactions = new TransactionTemplate(transactionManager);
        this.maxFileSizeBytes = maxFileSizeBytes;
    }

    // Envia um arquivo para a pasta informada.
    // parentId NULL significa enviar para a raiz.
    public DriveItem upload(Long ownerId, Long parentId, MultipartFile file) {
        validateFile(file);

        String originalName = originalFileName(file);
        String mimeType = file.getContentType() == null
                ? "application/octet-stream"
                : file.getContentType();
        String storageKey = storage.newStorageKey();

        // Tempo 1: preparação com trava, quota e reserva.
        DriveItem item = transactions.execute(status -> {
            UserAccount owner = quota.lockOwnerAndEnsureCanUpload(ownerId, file.getSize());
            DriveItem parent = drive.requireUploadParent(owner, parentId);
            String name = drive.freeUploadName(owner, parentId, originalName);

            DriveItem uploading = DriveItem.newFileUploading(
                    owner, parent, name, storageKey, mimeType);
            uploading.reserveUploadBytes(file.getSize());
            return items.saveAndFlush(uploading);
        });

        try {
            // Tempo 2: gravação do conteúdo no disco.
            StoredFile stored;
            try (InputStream content = file.getInputStream()) {
                stored = storage.store(storageKey, content);
            }

            // Tempo 3: finalização, item pronto para uso.
            return transactions.execute(status -> {
                DriveItem ready = items.findByIdAndOwnerId(item.getId(), ownerId)
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                                "ITEM_NOT_FOUND", "Item não encontrado."));
                ready.markReady(stored.sizeBytes(), stored.checksumSha256());
                return ready;
            });
        } catch (IOException | RuntimeException e) {
            // Falhou: limpa o disco e o banco para não sobrar
            // arquivo fantasma nem reserva presa na quota.
            storage.delete(storageKey);
            transactions.executeWithoutResult(status ->
                    items.findByIdAndOwnerId(item.getId(), ownerId)
                            .ifPresent(items::delete));
            if (e instanceof ApiException apiException) {
                throw apiException;
            }
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "UPLOAD_FAILED", "Não foi possível concluir o envio do arquivo.");
        }
    }

    // Conferências rápidas antes de qualquer gravação.
    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "EMPTY_FILE", "Selecione um arquivo para enviar.");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE,
                    "FILE_TOO_LARGE",
                    "O arquivo passa do tamanho máximo permitido.");
        }
    }

    // Extrai só o nome do arquivo, sem caminho. Alguns
    // navegadores antigos mandavam o caminho completo da
    // máquina do usuário, e isso nunca deve virar nome no drive.
    private String originalFileName(MultipartFile file) {
        String original = file.getOriginalFilename();
        if (original == null || original.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "INVALID_ITEM_NAME", "Informe o nome do arquivo.");
        }
        Path fileName = Path.of(original).getFileName();
        return fileName == null ? original : fileName.toString();
    }
}