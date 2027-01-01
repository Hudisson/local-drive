package com.hudisson.localdrive.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

// Um link público de compartilhamento de um arquivo.
//
// O token que vai na URL nunca é gravado: aqui fica só o
// hash SHA-256 dele. Por isso a URL completa só pode ser
// mostrada no momento da criação do link.
@Entity
@Table(name = "share_links")
public class ShareLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Arquivo compartilhado. O dono do link é o dono do
    // arquivo, por isso não existe coluna de dono aqui.
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "file_id", nullable = false)
    private DriveItem file;

    // Hash SHA-256 do token, em hexadecimal.
    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

    // Preenchido na revogação. NULL significa link ativo.
    @Column(name = "revoked_at")
    private Instant revokedAt;

    // Expiração opcional. NULL significa sem expiração,
    // que é a regra atual.
    @Column(name = "expires_at")
    private Instant expiresAt;

    // Quantidade de downloads feitos por este link.
    @Column(name = "download_count", nullable = false)
    private long downloadCount;

    // Momento do último download por este link.
    @Column(name = "last_accessed_at")
    private Instant lastAccessedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // Construtor vazio exigido pelo JPA.
    protected ShareLink() {
    }

    // Cria um link novo, ativo e sem expiração.
    // Quem gera o token e calcula o hash é o serviço.
    public ShareLink(DriveItem file, String tokenHash) {
        this.file = file;
        this.tokenHash = tokenHash;
        this.downloadCount = 0;
    }

    // ------------------------------------------------------------
    // Ações
    // ------------------------------------------------------------

    // Revoga o link. O acesso para imediatamente, mas a
    // linha continua no banco para auditoria.
    public void revoke() {
        if (this.revokedAt == null) {
            this.revokedAt = Instant.now();
        }
    }

    // Registra um download feito por este link.
    public void registerDownload() {
        this.downloadCount++;
        this.lastAccessedAt = Instant.now();
    }

    // O link pode ser usado agora?
    // Ativo é: não revogado e não expirado.
    public boolean isActive() {
        if (revokedAt != null) {
            return false;
        }
        return expiresAt == null || expiresAt.isAfter(Instant.now());
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    // ------------------------------------------------------------
    // Datas automáticas
    // ------------------------------------------------------------

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    // ------------------------------------------------------------
    // Leituras
    // ------------------------------------------------------------

    public Long getId() {
        return id;
    }

    public DriveItem getFile() {
        return file;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public long getDownloadCount() {
        return downloadCount;
    }

    public Instant getLastAccessedAt() {
        return lastAccessedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}