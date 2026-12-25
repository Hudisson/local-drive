package com.hudisson.localdrive.entity;

// Tipo de um item do drive.
//
// Um enum é uma lista FECHADA de valores possíveis: um item
// só pode ser um destes dois, nunca um texto qualquer.
// No banco, o valor é guardado como texto na coluna "type"
// da tabela drive_items: 'FILE' ou 'FOLDER'.
public enum DriveItemType {

    // Arquivo: tem conteúdo físico guardado no disco,
    // identificado pela coluna storage_key.
    FILE,

    // Pasta: não tem conteúdo próprio, só agrupa outros itens.
    // Os itens de dentro apontam para ela na coluna parent_id.
    FOLDER
}