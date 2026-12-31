package com.hudisson.localdrive.storage;

import com.hudisson.localdrive.exception.ApiException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * FileStorageService
 *
 * Cuida do conteúdo físico dos arquivos no disco.
 *
 * O banco guarda os metadados: nome, dono, pasta, tamanho.
 * Aqui fica só o conteúdo, gravado com um nome opaco gerado
 * por UUID, chamado de storageKey. Renomear ou mover um
 * arquivo no Drive não mexe no disco, porque o nome físico
 * não tem relação com o nome que o usuário vê.
 */
@Service
public class FileStorageService {

    // Resultado de uma gravação: a chave opaca do arquivo,
    // o tamanho real em bytes e o checksum SHA-256 do conteúdo.
    public record StoredFile(String storageKey, long sizeBytes, String checksumSha256) {
    }

    // Pasta raiz onde os conteúdos ficam gravados.
    // Vem da configuração app.storage.root, padrão ./data/storage.
    private final Path root;

    public FileStorageService(@Value("${app.storage.root:./data/storage}") String root) {
        // toAbsolutePath e normalize deixam o caminho limpo e
        // completo, para as conferências de segurança abaixo
        // compararem caminhos do mesmo jeito.
        this.root = Path.of(root).toAbsolutePath().normalize();
    }

    // Gera uma chave opaca nova, sem gravar nada ainda.
    // O upload usa a chave na preparação, antes do conteúdo
    // chegar ao disco.
    public String newStorageKey() {
        return UUID.randomUUID().toString();
    }

    // Grava o conteúdo usando uma chave já gerada.
    public StoredFile store(String storageKey, InputStream content) {
        return storeInternal(storageKey, content);
    }

    // Grava o conteúdo que chega em fluxo, pedaço por pedaço,
    // sem carregar o arquivo inteiro na memória. Durante a
    // gravação, conta os bytes e calcula o checksum.
    private StoredFile storeInternal(String storageKey, InputStream content) {
        Path target = resolve(storageKey);

        // Arquivo temporário: o conteúdo só ganha o nome final
        // quando a gravação termina. Se o upload cair no meio,
        // não sobra arquivo pela metade parecendo pronto.
        Path temporary = root.resolve(".tmp-" + storageKey);

        try {
            Files.createDirectories(root);
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long sizeBytes = 0;

            try (OutputStream output = Files.newOutputStream(temporary)) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = content.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    digest.update(buffer, 0, read);
                    sizeBytes += read;
                }
            }

            moveIntoPlace(temporary, target);
            String checksum = HexFormat.of().formatHex(digest.digest());
            return new StoredFile(storageKey, sizeBytes, checksum);
        } catch (IOException | NoSuchAlgorithmException e) {
            deleteQuietly(temporary);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "STORAGE_ERROR", "Não foi possível gravar o arquivo.");
        }
    }

    // Abre o conteúdo para leitura, usado no download.
    // Quem chama é responsável por fechar o fluxo.
    public InputStream open(String storageKey) {
        Path path = resolve(storageKey);
        if (!Files.isRegularFile(path)) {
            throw new ApiException(HttpStatus.NOT_FOUND,
                    "FILE_CONTENT_NOT_FOUND", "O conteúdo do arquivo não foi encontrado.");
        }
        try {
            return Files.newInputStream(path);
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "STORAGE_ERROR", "Não foi possível ler o arquivo.");
        }
    }

    // Apaga o conteúdo do disco. Usado na exclusão definitiva
    // e para limpar um upload que falhou no meio do caminho.
    public void delete(String storageKey) {
        try {
            Files.deleteIfExists(resolve(storageKey));
        } catch (IOException e) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "STORAGE_ERROR", "Não foi possível apagar o arquivo.");
        }
    }

    // Transforma a chave opaca no caminho físico, conferindo
    // que o resultado continua dentro da pasta raiz. Isso
    // impede uma chave adulterada, com ../ por exemplo, de
    // apontar para fora da área de armazenamento.
    private Path resolve(String storageKey) {
        Path path = root.resolve(storageKey).normalize();
        if (!path.startsWith(root)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "INVALID_STORAGE_KEY", "Chave de armazenamento inválida.");
        }
        return path;
    }

    // Move o temporário para o nome final. A movimentação
    // atômica garante que ou o arquivo aparece inteiro, ou
    // não aparece. Nem todo sistema de arquivos suporta,
    // por isso existe o caminho alternativo.
    private void moveIntoPlace(Path temporary, Path target) throws IOException {
        try {
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporary, target);
        }
    }

    // Apaga sem lançar erro. Usado na limpeza depois de uma
    // falha, onde o erro original é o que importa.
    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // Se nem limpar foi possível, o erro principal
            // já está sendo lançado para quem chamou.
        }
    }
}