package com.hudisson.localdrive.entity;

// Estado de um item do drive.
//
// No banco, o valor é guardado como texto na coluna "status"
// da tabela drive_items. A trava CHECK da migration garante
// que só estes três valores entram.
//
// Atenção: estar na lixeira NÃO é um status. A lixeira é
// controlada pela coluna deleted_at, separada desta.
public enum DriveItemStatus {

    // Pronto para uso: aparece na listagem, pode ser baixado,
    // renomeado, movido e compartilhado.
    // Pastas nascem neste estado.
    READY,

    // Arquivo ainda recebendo os bytes do upload.
    // Enquanto está assim, ele não aparece como pronto
    // e não pode ser baixado.
    UPLOADING,

    // Item isolado por segurança, uso futuro: por exemplo,
    // um arquivo que uma verificação futura considere suspeito.
    // Fica guardado, mas bloqueado para download.
    QUARANTINED
}