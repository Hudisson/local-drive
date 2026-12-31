package com.hudisson.localdrive.service;

import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import com.hudisson.localdrive.repository.UserAccountRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Regras de quota: quanto espaço o usuário tem, quanto já
// usou e se um novo arquivo cabe.
//
// O espaço usado é calculado somando o tamanho dos arquivos
// no banco, incluindo uploads em andamento, cujo tamanho é
// a reserva feita antes da gravação do conteúdo.
@Service
public class QuotaService {

    // Fotografia do espaço do usuário em um instante.
    public record Usage(long quotaBytes, long usedBytes, long freeBytes) {
    }

    private final DriveItemRepository items;
    private final UserAccountRepository users;

    public QuotaService(DriveItemRepository items, UserAccountRepository users) {
        this.items = items;
        this.users = users;
    }

    // Consulta o uso atual, sem travar nada. Serve para
    // mostrar o espaço na tela e no perfil do usuário.
    @Transactional(readOnly = true)
    public Usage usage(UserAccount owner) {
        long usedBytes = items.sumFileBytesByOwnerId(owner.getId());
        long freeBytes = Math.max(0, owner.getQuotaBytes() - usedBytes);
        return new Usage(owner.getQuotaBytes(), usedBytes, freeBytes);
    }

    // Trava a linha do usuário e confere se o arquivo cabe.
    // Quem chama precisa estar dentro de uma transação e
    // criar o item UPLOADING com a reserva logo em seguida,
    // ainda na mesma transação. É essa sequência, trava,
    // conferência e reserva, que impede uploads simultâneos
    // de estourarem a quota.
    public UserAccount lockOwnerAndEnsureCanUpload(Long ownerId, long incomingBytes) {
        UserAccount owner = users.findByIdForUpdate(ownerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "USER_NOT_FOUND", "Usuário não encontrado."));

        long usedBytes = items.sumFileBytesByOwnerId(ownerId);
        long freeBytes = owner.getQuotaBytes() - usedBytes;
        if (incomingBytes > freeBytes) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE,
        "QUOTA_EXCEEDED",
        "Espaço insuficiente. Libere espaço ou peça aumento de quota.");
        }
        return owner;
    }
}