package com.hudisson.localdrive.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;

// Um item do drive: um arquivo OU uma pasta.
//
// Cada objeto desta classe corresponde a uma linha da tabela
// drive_items. Quem diferencia arquivo de pasta é o campo type.
//
// As colunas geradas parent_key e active_name NÃO são mapeadas
// aqui: quem calcula e mantém essas colunas é o próprio banco.
@Entity
@Table(name = "drive_items")
public class DriveItem {

    // Identificador único, gerado pelo banco (auto_increment).
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Dono do item.
    // @ManyToOne: muitos itens pertencem a um único usuário.
    // FetchType.LAZY: o usuário só é carregado do banco quando
    // alguém realmente pedir, evitando consultas desnecessárias.
    // optional = false: todo item tem dono, sem exceção.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private UserAccount owner;

    // Pasta pai. NULL significa: o item está na raiz do usuário.
    // O tipo é a própria classe DriveItem: uma pasta
    // é um item que contém outros itens.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private DriveItem parent;

    // FILE (arquivo) ou FOLDER (pasta).
    // EnumType.STRING grava o NOME do valor no banco ("FILE"),
    // e não a posição dele na lista. Se um dia a ordem do enum
    // mudar, os dados antigos continuam corretos.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DriveItemType type;

    // Nome que o usuário vê, ex.: "Documentos" ou "contrato.pdf".
    @Column(nullable = false, length = 255)
    private String name;

    // Somente arquivos: nome opaco do conteúdo físico no disco.
    // O nome original nunca é usado no disco, assim renomear ou
    // mover o item não mexe no arquivo guardado.
    @Column(name = "storage_key", unique = true, length = 64)
    private String storageKey;

    // Somente arquivos: tipo do conteúdo, ex.: "application/pdf".
    @Column(name = "mime_type", length = 255)
    private String mimeType;

    // Somente arquivos: tamanho em bytes. Usado no cálculo da quota.
    @Column(name = "size_bytes")
    private Long sizeBytes;

    // Somente arquivos: impressão digital SHA-256 do conteúdo.
    @Column(name = "checksum_sha256", length = 64)
    private String checksumSha256;

    // Estado do item: READY, UPLOADING ou QUARANTINED.
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DriveItemStatus status;

    // Preenchido quando o item vai para a lixeira.
    // NULL = item ativo.
    @Column(name = "deleted_at")
    private Instant deletedAt;

    // Quando o item nasceu. updatable = false: depois de gravado,
    // este campo nunca mais muda.
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // Quando o item mudou pela última vez.
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // Construtor vazio exigido pelo JPA para montar o objeto
    // a partir de uma linha do banco. protected para ninguém
    // de fora criar um item vazio sem querer.
    protected DriveItem() {
    }

    // Construtor interno usado pelos métodos de criação abaixo.
    // Todo item nasce ativo (fora da lixeira) e com status definido.
    private DriveItem(UserAccount owner, DriveItem parent,
                      DriveItemType type, String name,
                      DriveItemStatus status) {
        this.owner = owner;
        this.parent = parent;
        this.type = type;
        this.name = name;
        this.status = status;
    }

    // Cria uma pasta nova. Pasta nasce pronta para uso.
    // parent NULL = pasta criada na raiz do usuário.
    public static DriveItem newFolder(UserAccount owner,
                                      DriveItem parent,
                                      String name) {
        return new DriveItem(owner, parent,
                DriveItemType.FOLDER, name, DriveItemStatus.READY);
    }

    // Cria o registro de um arquivo que ainda vai receber os bytes.
    // Nasce como UPLOADING e só vira READY quando o upload terminar
    // e markReady() for chamado.
    public static DriveItem newFileUploading(UserAccount owner,
                                             DriveItem parent,
                                             String name,
                                             String storageKey,
                                             String mimeType) {
        DriveItem item = new DriveItem(owner, parent,
                DriveItemType.FILE, name, DriveItemStatus.UPLOADING);
        item.storageKey = storageKey;
        item.mimeType = mimeType;
        return item;
    }

    // Marca o upload como concluído, guardando o tamanho final
    // e a impressão digital do conteúdo recebido.
    public void markReady(long sizeBytes, String checksumSha256) {
        this.sizeBytes = sizeBytes;
        this.checksumSha256 = checksumSha256;
        this.status = DriveItemStatus.READY;
    }

    // Registra o tamanho esperado antes de o conteúdo ser
    // gravado. Enquanto o item está UPLOADING, esse valor
    // funciona como reserva de quota: ele já entra na soma
    // do espaço usado, para uploads simultâneos não
    // estourarem o limite do usuário.
    public void reserveUploadBytes(long expectedSizeBytes) {
        this.sizeBytes = expectedSizeBytes;
    }

    // Renomeia o item. A validação do nome (vazio, caracteres
    // proibidos, nome repetido na pasta) fica na camada de serviço.
    public void rename(String newName) {
        this.name = newName;
    }

    // Move o item para outra pasta. parent NULL = mover para a raiz.
    // A validação (destino é pasta, é do mesmo dono, não é o próprio
    // item nem um descendente dele) fica na camada de serviço.
    public void moveTo(DriveItem newParent) {
        this.parent = newParent;
    }

    // Manda o item para a lixeira, anotando o momento da exclusão.
    // Nada é apagado de verdade aqui: é só uma marca na linha.
    public void moveToTrash() {
        this.deletedAt = Instant.now();
    }

    // Tira o item da lixeira, devolvendo ele ao uso normal.
    public void restore() {
        this.deletedAt = null;
    }

    // Atalhos de leitura para o código ficar mais claro:
    // item.isFolder() em vez de item.getType() == DriveItemType.FOLDER.
    public boolean isFolder() {
        return type == DriveItemType.FOLDER;
    }

    public boolean isFile() {
        return type == DriveItemType.FILE;
    }

    // true se o item está na lixeira.
    public boolean isTrashed() {
        return deletedAt != null;
    }

    // Antes de gravar pela primeira vez, preenche as datas.
    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    // Antes de cada atualização, renova a data de modificação.
    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    // Dois itens são "o mesmo" se tiverem o mesmo id.
    // Item ainda não gravado (id NULL) só é igual a si mesmo.
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof DriveItem that)) {
            return false;
        }
        return id != null && id.equals(that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    // Somente leitura de fora para dentro: sem setters genéricos,
    // as mudanças acontecem pelos métodos de ação acima.
    public Long getId() { return id; }
    public UserAccount getOwner() { return owner; }
    public DriveItem getParent() { return parent; }
    public DriveItemType getType() { return type; }
    public String getName() { return name; }
    public String getStorageKey() { return storageKey; }
    public String getMimeType() { return mimeType; }
    public Long getSizeBytes() { return sizeBytes; }
    public String getChecksumSha256() { return checksumSha256; }
    public DriveItemStatus getStatus() { return status; }
    public Instant getDeletedAt() { return deletedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}