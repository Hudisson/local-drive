package com.hudisson.localdrive.controller;

import com.hudisson.localdrive.dto.ShareLinkDtos.CreatedShareLinkResponse;
import com.hudisson.localdrive.dto.ShareLinkDtos.ShareLinkStatusResponse;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.security.AppUserDetails;
import com.hudisson.localdrive.service.AuthService;
import com.hudisson.localdrive.service.ShareLinkService;
import com.hudisson.localdrive.service.ShareLinkService.CreatedLink;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// Endpoints de gerenciamento do link público.
// Todos exigem login: só o dono mexe no link do arquivo.
// O download pelo visitante fica em outro controlador,
// na parte do acesso público.
@RestController
@RequestMapping("/api/drive/items/{itemId}/share-link")
public class ShareLinkController {

    private final AuthService auth;
    private final ShareLinkService shareLinks;

    public ShareLinkController(AuthService auth, ShareLinkService shareLinks) {
        this.auth = auth;
        this.shareLinks = shareLinks;
    }

    // Cria o link. A URL completa aparece só nesta resposta.
    @PostMapping
    public ResponseEntity<CreatedShareLinkResponse> create(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable Long itemId) {
        CreatedLink created = shareLinks.create(owner(principal), itemId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new CreatedShareLinkResponse(
                        created.url(), created.link().getCreatedAt()));
    }

    // Consulta o estado do link, sem revelar a URL.
    @GetMapping
    public ShareLinkStatusResponse status(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable Long itemId) {
        return shareLinks.status(owner(principal), itemId)
                .map(ShareLinkStatusResponse::from)
                .orElseGet(ShareLinkStatusResponse::inactive);
    }

    // Gera um link novo, revogando o anterior.
    @PostMapping("/rotate")
    public ResponseEntity<CreatedShareLinkResponse> rotate(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable Long itemId) {
        CreatedLink created = shareLinks.rotate(owner(principal), itemId);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new CreatedShareLinkResponse(
                        created.url(), created.link().getCreatedAt()));
    }

    // Revoga o link ativo.
    @DeleteMapping
    public ResponseEntity<Void> revoke(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable Long itemId) {
        shareLinks.revoke(owner(principal), itemId);
        return ResponseEntity.noContent().build();
    }

    // O dono vem sempre da sessão, nunca do pedido.
    private UserAccount owner(AppUserDetails principal) {
        return auth.getById(principal.getId());
    }
}