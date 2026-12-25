package com.hudisson.localdrive.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.hudisson.localdrive.entity.DriveItem;
import com.hudisson.localdrive.entity.UserAccount;
import com.hudisson.localdrive.exception.ApiException;
import com.hudisson.localdrive.repository.DriveItemRepository;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

// Testes das regras de pastas, sem banco e sem API.
// O repositório é um dublê (@Mock): cada teste ensina ele a
// responder o que o cenário precisa e confere a reação do serviço.
@ExtendWith(MockitoExtension.class)
class DriveItemServiceTest {

    @Mock
    DriveItemRepository items;

    DriveItemService drive;
    UserAccount owner;

    @BeforeEach
    void setUp() {
        drive = new DriveItemService(items);
        owner = new UserAccount("Hudisson", "hudisson@local.com", "hash", 5368709120L);
        setId(owner, 1L);
    }

    @Test
    void criarPastaComNomeRepetidoNaRaizEhRecusado() {
        // O dublê responde: já existe item ativo com esse nome na raiz.
        when(items.existsByOwnerIdAndParentIsNullAndNameAndDeletedAtIsNull(1L, "Documentos"))
                .thenReturn(true);

        ApiException erro = assertThrows(ApiException.class,
                () -> drive.createFolder(owner, null, "Documentos"));

        assertEquals("ITEM_NAME_ALREADY_EXISTS", erro.getCode());
        // E nada foi gravado.
        verify(items, never()).save(any());
    }

    @Test
    void criarPastaComBarraNoNomeEhRecusado() {
        ApiException erro = assertThrows(ApiException.class,
                () -> drive.createFolder(owner, null, "pasta/filha"));

        assertEquals("INVALID_ITEM_NAME", erro.getCode());
        verify(items, never()).save(any());
    }

    @Test
    void moverPastaParaDentroDeDescendenteEhRecusado() {
        // Arquivos (id 1) contém Contratos (id 2).
        DriveItem arquivos = folder(1L, null, "Arquivos");
        DriveItem contratos = folder(2L, arquivos, "Contratos");

        when(items.findByIdAndOwnerId(1L, 1L)).thenReturn(Optional.of(arquivos));
        when(items.findByIdAndOwnerId(2L, 1L)).thenReturn(Optional.of(contratos));

        // Tentar mover Arquivos para dentro de Contratos,
        // que está dentro dela mesma.
        ApiException erro = assertThrows(ApiException.class,
                () -> drive.move(owner, 1L, 2L));

        assertEquals("INVALID_MOVE_DESTINATION", erro.getCode());
    }

    @Test
    void lixeiraERestauracaoDePastaLevamOsFilhosJuntos() {
        
        DriveItem arquivos = folder(1L, null, "Arquivos");
        DriveItem contratos = folder(2L, arquivos, "Contratos");

        when(items.findByIdAndOwnerId(1L, 1L)).thenReturn(Optional.of(arquivos));
        when(items.findByOwnerIdAndParentId(1L, 1L)).thenReturn(List.of(contratos));
        when(items.findByOwnerIdAndParentId(1L, 2L)).thenReturn(List.of());

        // Manda Arquivos para a lixeira: Contratos vai junto.
        drive.moveToTrash(owner, 1L);
        assertTrue(arquivos.isTrashed());
        assertTrue(contratos.isTrashed());

        // Restaura Arquivos: Contratos volta junto.
        drive.restore(owner, 1L);
        assertFalse(arquivos.isTrashed());
        assertFalse(contratos.isTrashed());
    }

    @Test
    void restaurarComNomeOcupadoGanhaSufixo() {
        // Pasta na lixeira, e já existe outra ativa com o mesmo nome.
        DriveItem antiga = folder(1L, null, "Arquivos");
        antiga.moveToTrash();

        when(items.findByIdAndOwnerId(1L, 1L)).thenReturn(Optional.of(antiga));
        when(items.existsByOwnerIdAndParentIsNullAndNameAndDeletedAtIsNullAndIdNot(
                1L, "Arquivos", 1L)).thenReturn(true);
        when(items.existsByOwnerIdAndParentIsNullAndNameAndDeletedAtIsNullAndIdNot(
                1L, "Arquivos (restaurado)", 1L)).thenReturn(false);
        when(items.findByOwnerIdAndParentId(1L, 1L)).thenReturn(List.of());

        DriveItem restaurada = drive.restore(owner, 1L);

        assertEquals("Arquivos (restaurado)", restaurada.getName());
        assertFalse(restaurada.isTrashed());
    }

    // ------------------------------------------------------------
    // Ajudantes
    // ------------------------------------------------------------

    // Cria uma pasta já com id, como se tivesse vindo do banco.
    private DriveItem folder(Long id, DriveItem parent, String name) {
        DriveItem item = DriveItem.newFolder(owner, parent, name);
        setId(item, id);
        return item;
    }

    // Preenche o campo privado id usando reflexão.
    // Só em teste: no código de verdade, quem gera o id é o banco.
    private void setId(Object entity, Long id) {
        try {
            Field field = entity.getClass().getDeclaredField("id");
            field.setAccessible(true);
            field.set(entity, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Não foi possível definir o id no teste", e);
        }
    }
}