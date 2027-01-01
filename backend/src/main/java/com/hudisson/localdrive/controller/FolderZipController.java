package com.hudisson.localdrive.controller;

import com.hudisson.localdrive.dto.DriveDtos.FolderZipUploadResponse;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.security.AppUserDetails;
import com.hudisson.localdrive.service.AuthService;
import com.hudisson.localdrive.service.FolderZipService;
import com.hudisson.localdrive.service.FolderZipService.PreparedZip;
import com.hudisson.localdrive.service.FolderZipUploadService;
import com.hudisson.localdrive.service.FolderZipUploadService.UploadSummary;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.web.util.UriUtils;

// Download e upload de pasta compactada em ZIP.
//
// A base é /api/drive/folders e cada operação declara o
// restante do caminho: o download carrega o id da pasta,
// o upload não, porque a pasta ainda vai ser criada.
@RestController
@RequestMapping("/api/drive/folders")
public class FolderZipController {

    private final AuthService auth;
    private final FolderZipService folderZip;
    private final FolderZipUploadService folderZipUpload;

    public FolderZipController(AuthService auth,
                               FolderZipService folderZip,
                               FolderZipUploadService folderZipUpload) {
        this.auth = auth;
        this.folderZip = folderZip;
        this.folderZipUpload = folderZipUpload;
    }

    // Baixa a pasta compactada em ZIP, em fluxo.
    // StreamingResponseBody é a forma do Spring de enviar a
    // resposta enquanto ela é montada, sem esperar o ZIP
    // ficar pronto inteiro.
    @GetMapping("/{folderId}/download-zip")
    public ResponseEntity<StreamingResponseBody> downloadZip(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable Long folderId) {
        PreparedZip zip = folderZip.prepare(principal.getId(), folderId);

        String fileName = UriUtils.encode(
                zip.folderName() + ".zip", StandardCharsets.UTF_8);

        StreamingResponseBody body = output -> folderZip.write(zip, output);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.parseMediaType("application/zip"))
                .body(body);
    }

    // Envia uma pasta compactada em ZIP e recria a estrutura
    // dela no destino. O campo "file" carrega o ZIP e o
    // campo opcional "parentId" diz a pasta de destino.
    @PostMapping(value = "/upload-zip", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<FolderZipUploadResponse> uploadZip(
            @AuthenticationPrincipal AppUserDetails principal,
            @RequestParam(required = false) Long parentId,
            @RequestParam("file") MultipartFile file) {
        UserAccount owner = auth.getById(principal.getId());
        UploadSummary summary = folderZipUpload.upload(owner, parentId, file);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new FolderZipUploadResponse(
                        summary.foldersCreated(),
                        summary.filesCreated(),
                        summary.totalBytes()));
    }
}