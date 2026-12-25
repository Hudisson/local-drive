package com.hudisson.localdrive.entity;

public enum UserStatus {
    PENDING_CONFIRMATION,        // cadastrou, ainda não confirmou o e-mail
    ACTIVE,                      // conta funcionando
    BLOCKED,                     // bloqueado pela administração
    DELETION_PENDING             // pediu exclusão, aguardando o prazo de retenção
}
