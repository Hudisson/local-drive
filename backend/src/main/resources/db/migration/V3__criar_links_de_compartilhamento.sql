-- Tabela dos links públicos de compartilhamento.
-- Cada linha é um link já criado para um arquivo.
-- O token em si NUNCA é gravado: fica só o hash SHA-256
-- dele, em token_hash. Quem vazar o banco não consegue
-- reconstruir as URLs.
CREATE TABLE share_links (
    id BIGINT NOT NULL AUTO_INCREMENT,

    -- Arquivo compartilhado. Só arquivos entram aqui;
    -- a regra "pasta não compartilha" é conferida no serviço.
    file_id BIGINT NOT NULL,

    -- Hash SHA-256 do token, em hexadecimal: 64 caracteres.
    token_hash CHAR(64) NOT NULL,

    -- Preenchido quando o link é revogado. Revogar é lógico:
    -- a linha fica para auditoria, mas o acesso para na hora.
    revoked_at DATETIME(6) NULL,

    -- Expiração opcional. Na regra atual o link não expira,
    -- então nasce NULL. A coluna já existe para o futuro.
    expires_at DATETIME(6) NULL,

    -- Quantas vezes o arquivo foi baixado por este link
    -- e quando foi o último acesso.
    download_count BIGINT NOT NULL DEFAULT 0,
    last_accessed_at DATETIME(6) NULL,

    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,

    -- Coluna gerada que garante UM link ativo por arquivo:
    -- enquanto o link está ativo, ela vale o file_id e o
    -- índice único abaixo impede um segundo link ativo.
    -- Ao revogar, ela vira NULL, e NULLs podem coexistir
    -- num índice único, então links revogados se acumulam
    -- sem conflito.
    active_file_id BIGINT GENERATED ALWAYS AS (
        CASE WHEN revoked_at IS NULL THEN file_id ELSE NULL END
    ) STORED,

    PRIMARY KEY (id),

    -- O hash é único: dois links nunca têm o mesmo token.
    UNIQUE KEY uk_share_links_token_hash (token_hash),

    -- Um único link ativo por arquivo, garantido pelo banco
    -- inclusive em requisições simultâneas.
    UNIQUE KEY uk_share_links_active_file (active_file_id),

    -- Busca dos links de um arquivo.
    KEY idx_share_links_file (file_id),

    -- O arquivo precisa existir. ON DELETE RESTRICT: nada
    -- some em cascata escondida; quem apaga é a aplicação,
    -- na ordem certa.
    CONSTRAINT fk_share_links_file
        FOREIGN KEY (file_id) REFERENCES drive_items (id)
        ON DELETE RESTRICT
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;