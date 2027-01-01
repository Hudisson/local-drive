package com.hudisson.localdrive.controller;

import com.hudisson.localdrive.dto.ShareLinkDtos.PublicFileResponse;
import com.hudisson.localdrive.service.FileContentService.DownloadContent;
import com.hudisson.localdrive.service.ShareLinkService;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriUtils;

// Acesso público ao arquivo compartilhado, sem login.
// A autorização aqui é o próprio token do link: quem tem
// a URL baixa. Por isso o token é tratado como senha.
@RestController
@RequestMapping("/api/public/share/{token}")
public class PublicShareController {

    private final ShareLinkService shareLinks;

    public PublicShareController(ShareLinkService shareLinks) {
        this.shareLinks = shareLinks;
    }

    // Metadados mínimos do arquivo: nome, tipo e tamanho.
    @GetMapping
    public PublicFileResponse file(@PathVariable String token) {
        return PublicFileResponse.from(shareLinks.publicFile(token));
    }

    // Download do arquivo pelo link público.
    @GetMapping("/download")
    public ResponseEntity<InputStreamResource> download(@PathVariable String token) {
        DownloadContent download = shareLinks.download(token);
        String fileName = UriUtils.encode(download.name(), StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.parseMediaType(download.mimeType()))
                .contentLength(download.sizeBytes())
                .body(new InputStreamResource(download.content()));
    }
}