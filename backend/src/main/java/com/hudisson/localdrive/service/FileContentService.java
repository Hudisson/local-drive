package com.hudisson.localdrive.service;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import com.hudisson.localdrive.storage.FileStorageService;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// Download e exclusão definitiva de arquivos.
//
// Fica separado do DriveItemService porque aqui o assunto
// é o conteúdo físico no disco, e não só os metadados.
@Service
public class FileContentService {

    // Tudo que o controlador precisa para montar a resposta
    // de download: nome original, tipo, tamanho e o fluxo
    // de leitura. Quem recebe é responsável por fechar o fluxo.
    public record DownloadContent(String name, String mimeType,
                                  long sizeBytes, InputStream content) {
    }

    private final DriveItemRepository items;
    private final FileStorageService storage;
    private final TransactionTemplate transactions;

    public FileContentService(DriveItemRepository items,
                              FileStorageService storage,
                              PlatformTransactionManager transactionManager) {
        this.items = items;
        this.storage = storage;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    // Prepara o download de um arquivo pronto do usuário.
    // Arquivo na lixeira, ainda enviando ou de outro usuário
    // é tratado como não encontrado.
    public DownloadContent download(Long ownerId, Long itemId) {
        DriveItem item = transactions.execute(status -> {
            DriveItem found = requireItem(ownerId, itemId);
            if (found.isTrashed() || !found.isFile()
                    || found.getStatus() != com.hudisson.localdrive.entity.DriveItemStatus.READY) {
                throw itemNotFound();
            }
            return found;
        });

        InputStream content = storage.open(item.getStorageKey());
        String mimeType = item.getMimeType() == null
                ? "application/octet-stream"
                : item.getMimeType();
        long sizeBytes = item.getSizeBytes() == null ? 0 : item.getSizeBytes();
        return new DownloadContent(item.getName(), mimeType, sizeBytes, content);
    }

    // Exclui definitivamente um item que está na lixeira.
    // Apaga o conteúdo físico e a linha do banco, liberando
    // a quota. Se for pasta, apaga tudo que está dentro,
    // descendo nível por nível.
    public void deletePermanently(Long ownerId, Long itemId) {
        // Primeiro, numa transação curta, confere as regras e
        // coleta o item com todos os descendentes.
        List<DriveItem> all = transactions.execute(status -> {
            DriveItem item = requireItem(ownerId, itemId);
            if (!item.isTrashed()) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "ITEM_NOT_IN_TRASH",
                        "Só é possível excluir definitivamente um item da lixeira.");
            }
            List<DriveItem> collected = new ArrayList<>();
            collect(ownerId, item, collected);
            return collected;
        });

        // Depois apaga os conteúdos físicos. Se algo falhar
        // aqui, as linhas continuam no banco e dá para tentar
        // de novo, sem perder o rastro do que existe.
        for (DriveItem item : all) {
            if (item.isFile() && item.getStorageKey() != null) {
                storage.delete(item.getStorageKey());
            }
        }

        // Por fim apaga as linhas, dos filhos para os pais,
        // porque a chave estrangeira do pai não deixa apagar
        // uma pasta que ainda tem filhos no banco.
        transactions.executeWithoutResult(status -> {
            for (int i = all.size() - 1; i >= 0; i--) {
                items.deleteById(all.get(i).getId());
            }
        });
    }

    // Junta o item e todos os descendentes dele numa lista só.
    // Recursão: para cada filho, chama o método de novo.
    private void collect(Long ownerId, DriveItem item, List<DriveItem> collected) {
        collected.add(item);
        if (item.isFolder()) {
            for (DriveItem child : items.findByOwnerIdAndParentId(ownerId, item.getId())) {
                collect(ownerId, child, collected);
            }
        }
    }

    // Busca um item do usuário ou devolve erro 404.
    private DriveItem requireItem(Long ownerId, Long itemId) {
        return items.findByIdAndOwnerId(itemId, ownerId)
                .orElseThrow(this::itemNotFound);
    }

    private ApiException itemNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND,
                "ITEM_NOT_FOUND", "Item não encontrado.");
    }
}