package com.hudisson.localdrive.service;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.DriveItemStatus;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import com.hudisson.localdrive.storage.FileStorageService;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

// Download de uma pasta inteira compactada em ZIP.
//
// O ZIP é montado em fluxo, direto para a resposta HTTP:
// nada de montar o arquivo inteiro na memória nem gravar
// um ZIP temporário no disco.
@Service
public class FolderZipService {

    // Um item dentro do ZIP: o caminho dele na estrutura,
    // como "Documentos/Contratos/contrato.pdf", e a chave
    // do conteúdo no disco. Pasta tem storageKey NULL.
    public record ZipItem(String path, String storageKey) {
    }

    // Tudo que o controlador precisa: o nome da pasta,
    // para nomear o ZIP, e a lista de itens coletados.
    public record PreparedZip(String folderName, List<ZipItem> items) {
    }

    private final DriveItemRepository items;
    private final FileStorageService storage;
    private final TransactionTemplate transactions;

    public FolderZipService(DriveItemRepository items,
                            FileStorageService storage,
                            PlatformTransactionManager transactionManager) {
        this.items = items;
        this.storage = storage;
        this.transactions = new TransactionTemplate(transactionManager);
    }

    // Coleta a árvore da pasta numa transação curta.
    // A escrita do ZIP acontece depois, fora da transação,
    // porque pode demorar conforme o tamanho da pasta.
    public PreparedZip prepare(Long ownerId, Long folderId) {
        return transactions.execute(status -> {
            DriveItem folder = items.findByIdAndOwnerId(folderId, ownerId)
                    .orElseThrow(this::itemNotFound);

            if (folder.isTrashed()) {
                throw itemNotFound();
            }
            if (!folder.isFolder()) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "NOT_A_FOLDER",
                        "Somente pastas podem ser baixadas em ZIP.");
            }

            List<ZipItem> collected = new ArrayList<>();
            collect(ownerId, folder, folder.getName(), collected);
            return new PreparedZip(folder.getName(), collected);
        });
    }

    // Escreve o ZIP no fluxo de saída, item por item.
    // Cada arquivo é lido do disco e copiado em pedaços,
    // sem carregar o conteúdo inteiro na memória.
    public void write(PreparedZip zip, OutputStream output) throws IOException {
        try (ZipOutputStream zipOutput = new ZipOutputStream(output)) {
            for (ZipItem item : zip.items()) {
                zipOutput.putNextEntry(new ZipEntry(item.path()));

                if (item.storageKey() != null) {
                    try (InputStream content = storage.open(item.storageKey())) {
                        content.transferTo(zipOutput);
                    }
                }

                zipOutput.closeEntry();
            }
        }
    }

    // Desce a árvore montando o caminho de cada item.
    // Recursão: para cada subpasta, chama o método de novo.
    //
    // Ficam fora do ZIP: itens na lixeira e arquivos que
    // ainda não estão prontos, como upload em andamento.
    private void collect(Long ownerId, DriveItem folder,
                         String folderPath, List<ZipItem> collected) {
        // A própria pasta entra como entrada terminada em /,
        // para pastas vazias não sumirem da estrutura.
        collected.add(new ZipItem(folderPath + "/", null));

        for (DriveItem child : items.findByOwnerIdAndParentId(ownerId, folder.getId())) {
            if (child.isTrashed()) {
                continue;
            }

            String childPath = folderPath + "/" + child.getName();

            if (child.isFolder()) {
                collect(ownerId, child, childPath, collected);
            } else if (child.getStatus() == DriveItemStatus.READY) {
                collected.add(new ZipItem(childPath, child.getStorageKey()));
            }
        }
    }

    private ApiException itemNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND,
                "ITEM_NOT_FOUND", "Item não encontrado.");
    }
}