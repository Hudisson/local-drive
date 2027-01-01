package com.hudisson.localdrive.service;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import com.hudisson.localdrive.storage.FileStorageService;
import com.hudisson.localdrive.storage.FileStorageService.StoredFile;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

// Upload de uma pasta compactada em ZIP.
//
// O processo tem três tempos:
// 1. Inspeção: o ZIP é aberto e cada caminho é validado,
//    com limites contra Zip Slip e zip bomb.
// 2. Extração: o conteúdo de cada arquivo é gravado no
//    disco com chave opaca, ainda sem registro no banco.
// 3. Criação: numa transação, a quota é conferida com
//    trava e a árvore de pastas e arquivos é criada.
//
// Se algo falhar, os conteúdos extraídos são apagados.
@Service
public class FolderZipUploadService {

    // Resumo do que foi criado, para a resposta da API.
    public record UploadSummary(int foldersCreated, int filesCreated, long totalBytes) {
    }

    // Um arquivo já extraído para o disco, aguardando a
    // criação da árvore no banco.
    private record ExtractedFile(List<String> path, String storageKey,
                                 long sizeBytes, String checksumSha256,
                                 String mimeType) {
    }

    // Limites de segurança da descompactação.
    private static final int MAX_ENTRIES = 1000;
    private static final int MAX_DEPTH = 20;
    private static final long MAX_COMPRESSION_RATIO = 100;

    private final DriveItemRepository items;
    private final DriveItemService drive;
    private final QuotaService quota;
    private final FileStorageService storage;
    private final TransactionTemplate transactions;
    private final long maxFileSizeBytes;

    public FolderZipUploadService(DriveItemRepository items,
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
        this.transactions = new TransactionTemplate(transactionManager);
        this.maxFileSizeBytes = maxFileSizeBytes;
    }

    // Envia um ZIP e recria a estrutura dele no destino.
    // parentId NULL significa enviar para a raiz.
    public UploadSummary upload(UserAccount owner, Long parentId, MultipartFile file) {
        validateZipFile(file);

        Path temporaryZip = null;
        List<ExtractedFile> extracted = new ArrayList<>();
        Set<List<String>> folders = new HashSet<>();

        try {
            // O ZIP enviado vai para um arquivo temporário para
            // poder ser inspecionado antes da extração: assim
            // sabemos tamanhos e caminhos antes de gravar algo.
            temporaryZip = Files.createTempFile("local-drive-upload-", ".zip");
            file.transferTo(temporaryZip);

            long totalBytes = inspectAndExtract(
                    owner, temporaryZip, file.getSize(), extracted, folders);

            return createTree(owner, parentId, extracted, folders, totalBytes);
        } catch (ApiException e) {
            cleanup(extracted);
            throw e;
        } catch (IOException e) {
            cleanup(extracted);
            throw invalidZip("Não foi possível ler o arquivo ZIP enviado.");
        } finally {
            deleteQuietly(temporaryZip);
        }
    }

    // ------------------------------------------------------------
    // Inspeção e extração
    // ------------------------------------------------------------

    // Valida todas as entradas e extrai os arquivos.
    // Devolve o tamanho total descompactado.
    private long inspectAndExtract(UserAccount owner, Path zipPath, long compressedSize,
                                   List<ExtractedFile> extracted,
                                   Set<List<String>> folders) throws IOException {
        try (ZipFile zip = new ZipFile(zipPath.toFile())) {
            if (zip.size() == 0) {
                throw invalidZip("O arquivo ZIP está vazio.");
            }
            if (zip.size() > MAX_ENTRIES) {
                throw invalidZip("O ZIP tem itens demais. O limite é " + MAX_ENTRIES + ".");
            }

            Set<String> seenPaths = new HashSet<>();
            long totalBytes = 0;

            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                List<String> path = validateEntryPath(entry.getName());

                if (path.isEmpty()) {
                    continue;
                }

                // Pastas implícitas: os pais de cada caminho
                // também precisam existir na árvore.
                for (int i = 1; i < path.size(); i++) {
                    folders.add(path.subList(0, i));
                }

                if (entry.isDirectory()) {
                    folders.add(path);
                    continue;
                }

                String pathKey = String.join("/", path).toLowerCase(Locale.ROOT);
                if (!seenPaths.add(pathKey)) {
                    throw invalidZip("O ZIP tem caminho repetido: " + entry.getName());
                }

                long entrySize = entry.getSize();
                if (entrySize < 0 || entrySize > maxFileSizeBytes) {
                    throw new ApiException(HttpStatus.CONTENT_TOO_LARGE,
                            "FILE_TOO_LARGE",
                            "Um arquivo dentro do ZIP passa do tamanho máximo permitido.");
                }

                totalBytes += entrySize;
                if (totalBytes > owner.getQuotaBytes()) {
                    throw new ApiException(HttpStatus.CONTENT_TOO_LARGE,
                            "QUOTA_EXCEEDED",
                            "O conteúdo do ZIP é maior que a sua quota total.");
                }

                String storageKey = storage.newStorageKey();
                StoredFile stored;
                try (InputStream content = zip.getInputStream(entry)) {
                    stored = storage.store(storageKey, content);
                }

                extracted.add(new ExtractedFile(
                        path, storageKey, stored.sizeBytes(), stored.checksumSha256(),
                        mimeTypeOf(path.get(path.size() - 1))));
            }

            // Proteção contra zip bomb: conteúdo descompactado
            // desproporcional ao tamanho do ZIP.
            if (totalBytes > 10 * 1024 * 1024
                    && totalBytes > compressedSize * MAX_COMPRESSION_RATIO) {
                throw invalidZip("O ZIP tem taxa de compressão suspeita e foi recusado.");
            }

            if (extracted.isEmpty() && folders.isEmpty()) {
                throw invalidZip("O arquivo ZIP não tem conteúdo aproveitável.");
            }

            return totalBytes;
        }
    }

    // Valida o caminho de uma entrada do ZIP e devolve os
    // segmentos dele. É aqui que o Zip Slip é barrado:
    // caminho absoluto, ".." e segmentos vazios são recusados.
    private List<String> validateEntryPath(String entryName) {
        String normalized = entryName.replace('\\', '/');

        if (normalized.startsWith("/") || normalized.matches("^[A-Za-z]:.*")) {
            throw invalidZip("O ZIP contém caminho absoluto: " + entryName);
        }

        List<String> segments = new ArrayList<>();
        for (String segment : normalized.split("/")) {
            if (segment.isEmpty() || segment.equals(".")) {
                continue;
            }
            if (segment.equals("..")) {
                throw invalidZip("O ZIP contém caminho malicioso: " + entryName);
            }
            if (segment.length() > 255 || segment.chars().anyMatch(Character::isISOControl)) {
                throw invalidZip("O ZIP contém nome inválido: " + entryName);
            }
            segments.add(segment);
        }

        if (segments.size() > MAX_DEPTH) {
            throw invalidZip("O ZIP tem pastas profundas demais: " + entryName);
        }

        // Lixo de sistema operacional não vira arquivo no drive.
        if (!segments.isEmpty()
                && (segments.get(0).equals("__MACOSX")
                || segments.get(segments.size() - 1).equals(".DS_Store"))) {
            return List.of();
        }

        return segments;
    }

    // ------------------------------------------------------------
    // Criação da árvore
    // ------------------------------------------------------------

    // Cria pastas e arquivos no banco, numa transação só,
    // com a quota conferida e travada antes.
    private UploadSummary createTree(UserAccount owner, Long parentId,
                                     List<ExtractedFile> extracted,
                                     Set<List<String>> folders,
                                     long totalBytes) {
        return transactions.execute(status -> {
            UserAccount lockedOwner =
                    quota.lockOwnerAndEnsureCanUpload(owner.getId(), totalBytes);
            DriveItem destination = drive.requireUploadParent(lockedOwner, parentId);

            // Pastas primeiro, das mais rasas para as profundas,
            // para o pai sempre existir antes do filho.
            Map<List<String>, DriveItem> createdFolders = new HashMap<>();
            List<List<String>> orderedFolders = new ArrayList<>(folders);
            orderedFolders.sort(Comparator.comparingInt(List::size));

            int foldersCreated = 0;
            for (List<String> folderPath : orderedFolders) {
                DriveItem parent = folderPath.size() == 1
                        ? destination
                        : createdFolders.get(folderPath.subList(0, folderPath.size() - 1));
                String name = folderPath.get(folderPath.size() - 1);

                DriveItem existing = findActiveChild(lockedOwner, parent, name);
                if (existing != null && existing.isFolder()) {
                    // Pasta que já existe é reaproveitada:
                    // o conteúdo entra dentro dela.
                    createdFolders.put(folderPath, existing);
                } else {
                    String freeName = existing == null
                            ? name
                            : freeFolderName(lockedOwner, parent, name);
                    DriveItem folder = items.saveAndFlush(
                            DriveItem.newFolder(lockedOwner, parent, freeName));
                    createdFolders.put(folderPath, folder);
                    foldersCreated++;
                }
            }

            // Depois os arquivos, já prontos, porque o conteúdo
            // foi extraído antes desta transação.
            for (ExtractedFile file : extracted) {
                DriveItem parent = file.path().size() == 1
                        ? destination
                        : createdFolders.get(file.path().subList(0, file.path().size() - 1));
                Long parentIdOfFile = parent == null ? null : parent.getId();
                String name = drive.freeUploadName(
                        lockedOwner, parentIdOfFile, file.path().get(file.path().size() - 1));

                DriveItem item = DriveItem.newFileUploading(
                        lockedOwner, parent, name, file.storageKey(), file.mimeType());
                item.markReady(file.sizeBytes(), file.checksumSha256());
                items.saveAndFlush(item);
            }

            return new UploadSummary(foldersCreated, extracted.size(), totalBytes);
        });
    }

    // Procura um filho ativo com este nome, ignorando
    // maiúsculas, como a collation do banco faz.
    private DriveItem findActiveChild(UserAccount owner, DriveItem parent, String name) {
        List<DriveItem> children = parent == null
                ? items.findRootItems(owner.getId())
                : items.findFolderItems(owner.getId(), parent.getId());

        for (DriveItem child : children) {
            if (child.getName().equalsIgnoreCase(name)) {
                return child;
            }
        }
        return null;
    }

    // Nome livre para pasta quando o nome está ocupado por
    // um arquivo: "nome (1)", "nome (2)"...
    private String freeFolderName(UserAccount owner, DriveItem parent, String name) {
        Long parentId = parent == null ? null : parent.getId();
        for (int i = 1; ; i++) {
            String candidate = name + " (" + i + ")";
            boolean taken = parentId == null
                    ? items.existsByOwnerIdAndParentIsNullAndNameAndDeletedAtIsNull(
                            owner.getId(), candidate)
                    : items.existsByOwnerIdAndParentIdAndNameAndDeletedAtIsNull(
                            owner.getId(), parentId, candidate);
            if (!taken) {
                return candidate;
            }
        }
    }

    // ------------------------------------------------------------
    // Ajudantes
    // ------------------------------------------------------------

    private void validateZipFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "EMPTY_FILE", "Selecione um arquivo ZIP para enviar.");
        }
        if (file.getSize() > maxFileSizeBytes) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE,
                    "FILE_TOO_LARGE",
                    "O arquivo ZIP passa do tamanho máximo permitido.");
        }
    }

    // Tipo do arquivo pelo nome, para exibição futura.
    private String mimeTypeOf(String fileName) {
        String mimeType = URLConnection.guessContentTypeFromName(fileName);
        return mimeType == null ? "application/octet-stream" : mimeType;
    }

    // Apaga os conteúdos extraídos quando algo falha,
    // para não sobrar arquivo fantasma no disco.
    private void cleanup(List<ExtractedFile> extracted) {
        for (ExtractedFile file : extracted) {
            try {
                storage.delete(file.storageKey());
            } catch (RuntimeException ignored) {
                // O erro principal já está sendo lançado.
            }
        }
    }

    private void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // Arquivo temporário esquecido é limpo pelo sistema.
        }
    }

    private ApiException invalidZip(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ZIP", message);
    }
}