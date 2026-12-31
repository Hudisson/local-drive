package com.hudisson.localdrive.controller;

import com.hudisson.localdrive.dto.DriveDtos.CreateFolderRequest;
import com.hudisson.localdrive.dto.DriveDtos.ItemResponse;
import com.hudisson.localdrive.dto.DriveDtos.MoveItemRequest;
import com.hudisson.localdrive.dto.DriveDtos.RenameItemRequest;
import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.security.AppUserDetails;
import com.hudisson.localdrive.service.AuthService;
import com.hudisson.localdrive.service.DriveItemService;
import com.hudisson.localdrive.service.FileUploadService;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;

import com.hudisson.localdrive.dto.DriveDtos.UsageResponse;
import com.hudisson.localdrive.service.FileContentService;
import com.hudisson.localdrive.service.FileContentService.DownloadContent;
import com.hudisson.localdrive.service.QuotaService;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.web.util.UriUtils;

// Porta de entrada HTTP dos itens do drive.
//
// Ponto de segurança importante: o dono NUNCA vem do corpo do
// pedido. Ele vem da sessão, pelo @AuthenticationPrincipal.
// Se viesse do JSON, qualquer um poderia mandar o id de outro
// usuário e mexer no drive alheio.
@RestController
@RequestMapping("/api/drive")
public class DriveItemController {

    private final DriveItemService drive;
    private final AuthService auth;
    private final FileUploadService uploads;
    private final FileContentService contents;
    private final QuotaService quota;

    public DriveItemController(AuthService auth,
            DriveItemService drive,
            FileUploadService uploads,
            FileContentService contents,
            QuotaService quota) {
        this.auth = auth;
        this.drive = drive;
        this.uploads = uploads;
        this.contents = contents;
        this.quota = quota;
    }

    // Lista o conteúdo de uma pasta.
    // Sem parentId, lista a raiz: GET /api/drive/items
    // Com parentId, lista dentro dela: GET /api/drive/items?parentId=5
    @GetMapping("/items")
    public List<ItemResponse> list(
            @AuthenticationPrincipal AppUserDetails principal,
            @RequestParam(required = false) Long parentId) {
        return drive.list(owner(principal), parentId).stream()
                .map(ItemResponse::from)
                .toList();
    }

    // Busca itens pelo nome: GET /api/drive/items/search?q=contrato
    @GetMapping("/items/search")
    public List<ItemResponse> search(
            @AuthenticationPrincipal AppUserDetails principal,
            @RequestParam String q) {
        return drive.search(owner(principal), q).stream()
                .map(ItemResponse::from)
                .toList();
    }

    // Lista a lixeira: GET /api/drive/trash
    @GetMapping("/trash")
    public List<ItemResponse> trash(
            @AuthenticationPrincipal AppUserDetails principal) {
        return drive.listTrash(owner(principal)).stream()
                .map(ItemResponse::from)
                .toList();
    }

    // Cria uma pasta: POST /api/drive/folders
    // Corpo: { "parentId": null, "name": "Documentos" }
    // Responde 201 (criado) com os dados da pasta nova.
    @PostMapping("/folders")
    @ResponseStatus(HttpStatus.CREATED)
    public ItemResponse createFolder(
            @AuthenticationPrincipal AppUserDetails principal,
            @Valid @RequestBody CreateFolderRequest request) {
        return ItemResponse.from(
                drive.createFolder(owner(principal), request.parentId(), request.name()));
    }

    // Envia um arquivo para a raiz ou para uma pasta.
    // O pedido é multipart: o campo "file" carrega o arquivo
    // e o campo opcional "parentId" diz a pasta de destino.
    @PostMapping(value = "/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ItemResponse> upload(
            @AuthenticationPrincipal AppUserDetails principal,
            @RequestParam(required = false) Long parentId,
            @RequestParam("file") MultipartFile file) {
        DriveItem item = uploads.upload(principal.getId(), parentId, file);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ItemResponse.from(item));
    }

    // Baixa o conteúdo de um arquivo.
    // O nome original vai no cabeçalho Content-Disposition,
    // codificado em UTF-8 para acentos e espaços sobreviverem.
    @GetMapping("/items/{id}/download")
    public ResponseEntity<InputStreamResource> download(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable Long id) {
        DownloadContent download = contents.download(principal.getId(), id);
        String fileName = UriUtils.encode(download.name(), StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename*=UTF-8''" + fileName)
                .contentType(MediaType.parseMediaType(download.mimeType()))
                .contentLength(download.sizeBytes())
                .body(new InputStreamResource(download.content()));
    }

    // Exclui definitivamente um item da lixeira,
    // apagando o conteúdo e liberando a quota.
    @DeleteMapping("/items/{id}/permanent")
    public ResponseEntity<Void> deletePermanently(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable Long id) {
        contents.deletePermanently(principal.getId(), id);
        return ResponseEntity.noContent().build();
    }

    // Mostra quota, espaço usado e espaço livre do usuário.
    @GetMapping("/usage")
    public UsageResponse usage(@AuthenticationPrincipal AppUserDetails principal) {
        UserAccount owner = auth.getById(principal.getId());
        QuotaService.Usage usage = quota.usage(owner);
        return new UsageResponse(usage.quotaBytes(), usage.usedBytes(), usage.freeBytes());
    }

    // Renomeia um item: PATCH /api/drive/items/5/rename
    // Corpo: { "name": "Novo nome" }
    @PatchMapping("/items/{id}/rename")
    public ItemResponse rename(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable Long id,
            @Valid @RequestBody RenameItemRequest request) {
        return ItemResponse.from(
                drive.rename(owner(principal), id, request.name()));
    }

    // Move um item: POST /api/drive/items/5/move
    // Corpo: { "newParentId": 3 } ou { "newParentId": null } para a raiz.
    @PostMapping("/items/{id}/move")
    public ItemResponse move(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable Long id,
            @RequestBody MoveItemRequest request) {
        return ItemResponse.from(
                drive.move(owner(principal), id, request.newParentId()));
    }

    // Manda um item para a lixeira: DELETE /api/drive/items/5
    // Não apaga de verdade: é a lixeira. Responde 204 (sem corpo).
    @DeleteMapping("/items/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void moveToTrash(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable Long id) {
        drive.moveToTrash(owner(principal), id);
    }

    // Restaura um item da lixeira: POST /api/drive/items/5/restore
    @PostMapping("/items/{id}/restore")
    public ItemResponse restore(
            @AuthenticationPrincipal AppUserDetails principal,
            @PathVariable Long id) {
        return ItemResponse.from(drive.restore(owner(principal), id));
    }

    // Transforma o crachá da sessão no usuário completo.
    // O principal guarda só id, nome e e-mail; o serviço
    // trabalha com a entidade UserAccount.
    private UserAccount owner(AppUserDetails principal) {
        return auth.getById(principal.getId());
    }
}