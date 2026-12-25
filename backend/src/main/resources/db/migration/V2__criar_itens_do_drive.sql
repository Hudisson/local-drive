-- ============================================================
-- V2: cria a tabela drive_items, o coração do Local Drive.
--
-- Arquivos e pastas moram na MESMA tabela:
--   type = 'FOLDER' -> é uma pasta
--   type = 'FILE'   -> é um arquivo
--
-- A coluna parent_id diz dentro de qual pasta o item está.
-- parent_id NULL significa: o item está na raiz do usuário.
-- A raiz é virtual, não existe uma linha de "pasta raiz".
-- ============================================================

CREATE TABLE drive_items (
    -- Identificador único do item, gerado pelo banco.
    id BIGINT NOT NULL AUTO_INCREMENT,

    -- Dono do item. Todo item pertence a exatamente um usuário.
    owner_id BIGINT NOT NULL,

    -- Pasta pai. NULL = raiz virtual do usuário.
    -- Aponta para outra linha desta mesma tabela.
    parent_id BIGINT NULL,

    -- Tipo do item: 'FILE' (arquivo) ou 'FOLDER' (pasta).
    type VARCHAR(20) NOT NULL,

    -- Nome que o usuário vê, ex.: "Documentos" ou "contrato.pdf".
    name VARCHAR(255) NOT NULL,

    -- Somente para arquivos: nome opaco do arquivo físico no disco,
    -- ex.: um UUID. O nome original nunca é usado no disco, assim
    -- renomear ou mover o item não mexe no arquivo guardado.
    storage_key VARCHAR(64) NULL,

    -- Somente para arquivos: tipo do conteúdo, ex.: "application/pdf".
    mime_type VARCHAR(255) NULL,

    -- Somente para arquivos: tamanho em bytes. Usado na quota.
    size_bytes BIGINT NULL,

    -- Somente para arquivos: impressão digital SHA-256 do conteúdo.
    -- Serve para conferir integridade e, no futuro, deduplicar.
    checksum_sha256 CHAR(64) NULL,

    -- Estado do item: 'READY' (pronto), 'UPLOADING' (recebendo)
    -- ou 'QUARANTINED' (isolado, uso futuro).
    status VARCHAR(20) NOT NULL DEFAULT 'READY',

    -- Preenchido quando o item vai para a lixeira.
    -- NULL = item ativo. A quota só é liberada na exclusão definitiva.
    deleted_at DATETIME(6) NULL,

    -- Auditoria básica: quando nasceu e quando mudou pela última vez.
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,

    -- Coluna gerada: transforma parent_id NULL em 0.
    -- Sem isso, o índice único de nome não funcionaria na raiz,
    -- porque no MySQL NULL nunca é igual a NULL.
    parent_key BIGINT GENERATED ALWAYS AS (COALESCE(parent_id, 0)) STORED,

    -- Coluna gerada: guarda o nome só enquanto o item está ativo.
    -- Na lixeira vira NULL, e o MySQL permite vários NULL no índice
    -- único. É assim que "dois itens ativos com o mesmo nome na
    -- mesma pasta" fica proibido, mas a lixeira pode ter repetidos.
    active_name VARCHAR(255) GENERATED ALWAYS AS (
        CASE WHEN deleted_at IS NULL THEN name ELSE NULL END
    ) STORED,

    PRIMARY KEY (id),

    -- Regra de ouro da navegação: nome ativo único por dono e pasta.
    -- Vale entre arquivos e pastas: não pode ter pasta "Fotos"
    -- e arquivo "Fotos" lado a lado.
    UNIQUE KEY uk_drive_items_active_name (owner_id, parent_key, active_name),

    -- Cada arquivo físico tem uma única chave no disco.
    UNIQUE KEY uk_drive_items_storage_key (storage_key),

    -- Índice para listar o conteúdo de uma pasta rapidamente.
    KEY idx_drive_items_owner_parent (owner_id, parent_id, deleted_at),

    -- Índice para a busca por nome dentro do drive do usuário.
    KEY idx_drive_items_owner_name (owner_id, name),

    -- O dono precisa existir na tabela users.
    -- RESTRICT: o banco impede apagar um usuário que ainda tem itens;
    -- quem apaga de verdade é a aplicação, na ordem certa.
    CONSTRAINT fk_drive_items_owner
        FOREIGN KEY (owner_id) REFERENCES users (id)
        ON DELETE RESTRICT,

    -- A pasta pai, quando existe, precisa ser um item válido.
    CONSTRAINT fk_drive_items_parent
        FOREIGN KEY (parent_id) REFERENCES drive_items (id)
        ON DELETE RESTRICT,

    -- Trava de sanidade: tipo só pode ser FILE ou FOLDER.
    CONSTRAINT chk_drive_items_type
        CHECK (type IN ('FILE', 'FOLDER')),

    -- Trava de sanidade: status só pode ser um dos três estados.
    CONSTRAINT chk_drive_items_status
        CHECK (status IN ('READY', 'UPLOADING', 'QUARANTINED')),

    -- Tamanho nunca pode ser negativo.
    CONSTRAINT chk_drive_items_size
        CHECK (size_bytes IS NULL OR size_bytes >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;