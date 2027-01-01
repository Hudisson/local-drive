package com.hudisson.localdrive.repository;

import com.hudisson.localdrive.entity.ShareLink;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

// Consultas sobre os links públicos de compartilhamento.
public interface ShareLinkRepository extends JpaRepository<ShareLink, Long> {

    // O link ativo de um arquivo, se existir.
    // RevokedAtIsNull significa "não revogado".
    // Como o banco garante no máximo um ativo por arquivo,
    // o retorno é Optional, e não uma lista.
    Optional<ShareLink> findByFileIdAndRevokedAtIsNull(Long fileId);

    // Busca pelo hash do token. É assim que o acesso público
    // encontra o link: o visitante apresenta o token, o
    // serviço calcula o hash e procura por ele, sem nunca
    // comparar o token em texto puro com o banco.
    Optional<ShareLink> findByTokenHash(String tokenHash);
}