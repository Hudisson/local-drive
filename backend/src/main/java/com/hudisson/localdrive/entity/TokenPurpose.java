package com.hudisson.localdrive.entity;

public enum TokenPurpose {
    EMAIL_CONFIRMATION,             // confirmar o e-mail no cadastro
    PASSWORD_RESET,                 // redefinir a senha esquecida
    ACCOUNT_DELETION_CANCEL         // cancelar a exclusão da conta (etapa futura; já previsto)
}
