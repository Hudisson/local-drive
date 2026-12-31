package com.hudisson.localdrive.service;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

// Regras de negócio dos itens do drive: criar pasta, listar,
// renomear, mover, buscar, mandar para a lixeira e restaurar.
//
// @Service marca a classe como componente do Spring, para ela
// poder ser injetada no controlador depois.
// @Transactional: cada método público roda dentro de uma
// transação. Se algo der errado no meio, o banco desfaz tudo,
// sem deixar metade da operação gravada.
@Service
@Transactional
public class DriveItemService {

    private final DriveItemRepository items;

    // O Spring entrega o repositório pronto neste construtor. (Injeção de
    // dependência)
    public DriveItemService(DriveItemRepository items) {
        this.items = items;
    }

    // ------------------------------------------------------------
    // Listagem e busca (somente leitura)
    // ------------------------------------------------------------

    // Lista o conteúdo de uma pasta.
    // parentId NULL = listar a raiz do usuário.
    @Transactional(readOnly = true)
    public List<DriveItem> list(UserAccount owner, Long parentId) {
        if (parentId == null) {
            return items.findRootItems(owner.getId());
        }
        // Confere se a pasta existe, é do usuário e está ativa
        // antes de listar o que há dentro dela.
        requireActiveFolder(owner, parentId);
        return items.findFolderItems(owner.getId(), parentId);
    }

    // Busca itens pelo nome em todo o drive do usuário.
    @Transactional(readOnly = true)
    public List<DriveItem> search(UserAccount owner, String trecho) {
        String termo = trecho == null ? "" : trecho.trim();
        if (termo.isEmpty()) {
            return List.of();
        }
        return items.findByOwnerIdAndNameContainingIgnoreCaseAndDeletedAtIsNullOrderByNameAsc(
                owner.getId(), termo);
    }

    // Lista a lixeira do usuário.
    @Transactional(readOnly = true)
    public List<DriveItem> listTrash(UserAccount owner) {
        return items.findByOwnerIdAndDeletedAtIsNotNullOrderByDeletedAtDesc(
                owner.getId());
    }

    // ------------------------------------------------------------
    // Criar, renomear e mover
    // ------------------------------------------------------------

    // Cria uma pasta nova.
    // parentId NULL = criar na raiz.
    public DriveItem createFolder(UserAccount owner, Long parentId, String name) {
        String nome = validateName(name);
        DriveItem parent = parentId == null
                ? null
                : requireActiveFolder(owner, parentId);

        // Nome repetido na mesma pasta é recusado com erro claro.
        if (nameTaken(owner.getId(), parentId, nome, null)) {
            throw nameAlreadyExists();
        }

        return items.save(DriveItem.newFolder(owner, parent, nome));
    }

    // Renomeia um item ativo (arquivo ou pasta).
    public DriveItem rename(UserAccount owner, Long itemId, String newName) {
        DriveItem item = requireActiveItem(owner, itemId);
        String nome = validateName(newName);

        // Confere conflito com OUTRO item da mesma pasta.
        Long parentId = item.getParent() == null ? null : item.getParent().getId();
        if (nameTaken(owner.getId(), parentId, nome, item.getId())) {
            throw nameAlreadyExists();
        }

        item.rename(nome);
        return item;
    }

    // Move um item para outra pasta.
    // newParentId NULL = mover para a raiz.
    public DriveItem move(UserAccount owner, Long itemId, Long newParentId) {
        DriveItem item = requireActiveItem(owner, itemId);
        DriveItem newParent = newParentId == null
                ? null
                : requireActiveFolder(owner, newParentId);

        // Trava principal: uma pasta não pode ir para dentro
        // dela mesma nem de uma descendente dela. Sem isso,
        // a árvore viraria um ciclo.
        if (newParent != null && isSameOrDescendant(item, newParent)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "INVALID_MOVE_DESTINATION",
                    "Uma pasta não pode ser movida para dentro dela mesma.");
        }

        // No destino, o nome precisa estar livre.
        if (nameTaken(owner.getId(), newParentId, item.getName(), item.getId())) {
            throw nameAlreadyExists();
        }

        item.moveTo(newParent);
        return item;
    }

    // ------------------------------------------------------------
    // Lixeira
    // ------------------------------------------------------------

    // Manda um item para a lixeira. Se for pasta, todo o
    // conteúdo vai junto, descendo nível por nível.
    public void moveToTrash(UserAccount owner, Long itemId) {
        DriveItem item = requireActiveItem(owner, itemId);
        trashRecursively(owner.getId(), item);
    }

    // Restaura um item da lixeira.
    // Volta para a pasta original; se ela não existe mais ou
    // também está na lixeira, volta para a raiz.
    // Se o nome estiver ocupado no destino, ganha "(restaurado)".
    public DriveItem restore(UserAccount owner, Long itemId) {
        DriveItem item = requireItem(owner, itemId);
        if (!item.isTrashed()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "ITEM_NOT_IN_TRASH",
                    "Este item não está na lixeira.");
        }

        Instant trashedAt = item.getDeletedAt();

        // Decide o destino da restauração.
        DriveItem parent = item.getParent();
        if (parent != null && parent.isTrashed()) {
            parent = null;
            item.moveTo(null);
        }
        Long parentId = parent == null ? null : parent.getId();

        // Se o nome estiver ocupado, procura um nome livre
        // com o sufixo "(restaurado)".
        if (nameTaken(owner.getId(), parentId, item.getName(), item.getId())) {
            item.rename(freeRestoredName(owner.getId(), parentId, item));
        }

        item.restore();

        // Se for pasta, os filhos que foram para a lixeira junto
        // com ela voltam também. Filhos excluídos ANTES dela,
        // por conta própria, continuam na lixeira: é por isso
        // que comparamos o momento da exclusão.
        if (item.isFolder()) {
            restoreChildren(owner.getId(), item, trashedAt);
        }

        return item;
    }

    // ------------------------------------------------------------
    // Apoio ao upload
    // ------------------------------------------------------------

    // Valida a pasta de destino de um upload.
    // parentId NULL significa enviar para a raiz.
    public DriveItem requireUploadParent(UserAccount owner, Long parentId) {
        return parentId == null ? null : requireActiveFolder(owner, parentId);
    }

    // Escolhe um nome livre para o arquivo enviado.
    // Se já existir item com o mesmo nome no destino, o novo
    // ganha sufixo automático: "relatorio.pdf",
    // "relatorio (1).pdf", "relatorio (2).pdf"...
    public String freeUploadName(UserAccount owner, Long parentId, String rawName) {
        String nome = validateName(rawName);
        if (!nameTaken(owner.getId(), parentId, nome, null)) {
            return nome;
        }

        // Separa nome e extensão para o sufixo entrar antes dela.
        int dot = nome.lastIndexOf('.');
        String base = dot > 0 ? nome.substring(0, dot) : nome;
        String extension = dot > 0 ? nome.substring(dot) : "";

        for (int i = 1;; i++) {
            String suffix = " (" + i + ")";
            // Mantém o nome final dentro do limite de 255,
            // cortando a base se for preciso.
            int maxBase = 255 - suffix.length() - extension.length();
            String trimmedBase = base.length() > maxBase
                    ? base.substring(0, maxBase)
                    : base;
            String candidate = trimmedBase + suffix + extension;
            if (!nameTaken(owner.getId(), parentId, candidate, null)) {
                return candidate;
            }
        }
    }

    // ------------------------------------------------------------
    // Ajudantes internos
    // ------------------------------------------------------------

    // Busca um item do usuário ou devolve erro 404.
    // Item de outro usuário também cai aqui: para quem pediu,
    // é como se ele não existisse.
    private DriveItem requireItem(UserAccount owner, Long itemId) {
        return items.findByIdAndOwnerId(itemId, owner.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND,
                        "ITEM_NOT_FOUND",
                        "Item não encontrado."));
    }

    // Como requireItem, mas recusando item que está na lixeira.
    private DriveItem requireActiveItem(UserAccount owner, Long itemId) {
        DriveItem item = requireItem(owner, itemId);
        if (item.isTrashed()) {
            throw new ApiException(HttpStatus.NOT_FOUND,
                    "ITEM_NOT_FOUND",
                    "Item não encontrado.");
        }
        return item;
    }

    // Busca uma pasta ativa do usuário.
    // Recusa se o id for de um arquivo: arquivo não contém itens.
    private DriveItem requireActiveFolder(UserAccount owner, Long folderId) {
        DriveItem folder = requireActiveItem(owner, folderId);
        if (!folder.isFolder()) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "NOT_A_FOLDER",
                    "O destino informado não é uma pasta.");
        }
        return folder;
    }

    // Limpa e valida o nome de um item.
    // Devolve o nome já sem espaços nas pontas.
    private String validateName(String name) {
        String nome = name == null ? "" : name.trim();

        if (nome.isEmpty()) {
            throw invalidName("Informe um nome.");
        }
        if (nome.length() > 255) {
            throw invalidName("O nome pode ter no máximo 255 caracteres.");
        }
        if (nome.equals(".") || nome.equals("..")) {
            throw invalidName("Este nome não é permitido.");
        }
        // Barra e contrabarra são separadores de caminho;
        // caracteres de controle não fazem sentido num nome.
        for (char c : nome.toCharArray()) {
            if (c == '/' || c == '\\' || Character.isISOControl(c)) {
                throw invalidName("O nome contém caracteres não permitidos.");
            }
        }
        return nome;
    }

    // Já existe item ativo com este nome neste lugar?
    // excludeId serve para ignorar o próprio item ao renomear
    // ou mover. NULL significa "não excluir ninguém".
    private boolean nameTaken(Long ownerId, Long parentId,
            String name, Long excludeId) {
        if (parentId == null) {
            return excludeId == null
                    ? items.existsByOwnerIdAndParentIsNullAndNameAndDeletedAtIsNull(
                            ownerId, name)
                    : items.existsByOwnerIdAndParentIsNullAndNameAndDeletedAtIsNullAndIdNot(
                            ownerId, name, excludeId);
        }
        return excludeId == null
                ? items.existsByOwnerIdAndParentIdAndNameAndDeletedAtIsNull(
                        ownerId, parentId, name)
                : items.existsByOwnerIdAndParentIdAndNameAndDeletedAtIsNullAndIdNot(
                        ownerId, parentId, name, excludeId);
    }

    // O destino é o próprio item ou está dentro dele?
    // Sobe pela cadeia de pais do destino: se encontrar o item
    // no caminho, o destino está dentro dele.
    private boolean isSameOrDescendant(DriveItem item, DriveItem destination) {
        DriveItem atual = destination;
        while (atual != null) {
            if (atual.getId().equals(item.getId())) {
                return true;
            }
            atual = atual.getParent();
        }
        return false;
    }

    // Manda o item e, se for pasta, todos os descendentes
    // ativos para a lixeira. Recursão: o método chama ele
    // mesmo para cada filho.
    //
    // A ordem importa: o item é marcado ANTES dos filhos.
    // Assim, todo filho excluído junto tem deletedAt igual
    // ou posterior ao da pasta, e a restauração consegue
    // reconhecer quem foi para a lixeira em grupo.
    private void trashRecursively(Long ownerId, DriveItem item) {
        item.moveToTrash();
        if (item.isFolder()) {
            for (DriveItem child : items.findByOwnerIdAndParentId(ownerId, item.getId())) {
                if (!child.isTrashed()) {
                    trashRecursively(ownerId, child);
                }
            }
        }
    }

    // Restaura os filhos que foram para a lixeira junto com
    // a pasta: aqueles excluídos no mesmo momento ou depois
    // dela. Quem foi excluído antes, sozinho, fica na lixeira.
    private void restoreChildren(Long ownerId, DriveItem folder, Instant trashedAt) {
        for (DriveItem child : items.findByOwnerIdAndParentId(ownerId, folder.getId())) {
            if (child.isTrashed() && !child.getDeletedAt().isBefore(trashedAt)) {
                child.restore();
                if (child.isFolder()) {
                    restoreChildren(ownerId, child, trashedAt);
                }
            }
        }
    }

    // Procura um nome livre para o item restaurado:
    // "nome (restaurado)", "nome (restaurado 2)", e assim por diante.
    private String freeRestoredName(Long ownerId, Long parentId, DriveItem item) {
        String base = item.getName() + " (restaurado)";
        if (!nameTaken(ownerId, parentId, base, item.getId())) {
            return base;
        }
        for (int i = 2;; i++) {
            String candidate = item.getName() + " (restaurado " + i + ")";
            if (!nameTaken(ownerId, parentId, candidate, item.getId())) {
                return candidate;
            }
        }
    }

    private ApiException invalidName(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ITEM_NAME", message);
    }

    private ApiException nameAlreadyExists() {
        return new ApiException(HttpStatus.CONFLICT,
                "ITEM_NAME_ALREADY_EXISTS",
                "Já existe um item com esse nome neste lugar.");
    }
}