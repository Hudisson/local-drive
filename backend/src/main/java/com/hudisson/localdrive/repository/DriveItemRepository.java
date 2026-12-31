package com.hudisson.localdrive.repository;

import com.hudisson.localdrive.entity.DriveItem;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


// Consultas sobre os itens do drive (arquivos e pastas).
//
// Regra que vale para TODOS os métodos: sempre filtrar pelo
// dono (ownerId). Assim, mesmo que alguém chute o id de um
// item de outro usuário, a consulta simplesmente não encontra.
public interface DriveItemRepository extends JpaRepository<DriveItem, Long> {

        // Busca um item pelo id, mas só se ele pertencer ao usuário.
        // É a porta de entrada de quase toda operação: renomear,
        // mover, excluir, baixar.
        Optional<DriveItem> findByIdAndOwnerId(Long id, Long ownerId);

        // Lista o conteúdo da RAIZ do usuário: itens ativos
        // (fora da lixeira) sem pasta pai.
        // Pastas primeiro, depois arquivos, cada grupo de A a Z.
        @Query("""
                        SELECT i FROM DriveItem i
                        WHERE i.owner.id = :ownerId
                          AND i.parent IS NULL
                          AND i.deletedAt IS NULL
                        ORDER BY CASE WHEN i.type = com.hudisson.localdrive.entity.DriveItemType.FOLDER
                                      THEN 0 ELSE 1 END,
                                 i.name ASC
                        """)
        List<DriveItem> findRootItems(@Param("ownerId") Long ownerId);

        // Lista o conteúdo de uma pasta: itens ativos cujo pai
        // é a pasta informada. Mesma ordenação da raiz.
        @Query("""
                        SELECT i FROM DriveItem i
                        WHERE i.owner.id = :ownerId
                          AND i.parent.id = :parentId
                          AND i.deletedAt IS NULL
                        ORDER BY CASE WHEN i.type = com.hudisson.localdrive.entity.DriveItemType.FOLDER
                                      THEN 0 ELSE 1 END,
                                 i.name ASC
                        """)
        List<DriveItem> findFolderItems(@Param("ownerId") Long ownerId,
                        @Param("parentId") Long parentId);

        // Todos os filhos diretos de uma pasta, incluindo os que
        // estão na lixeira. Usado para mandar uma pasta inteira
        // para a lixeira e para excluir definitivamente, descendo
        // nível por nível.
        List<DriveItem> findByOwnerIdAndParentId(Long ownerId, Long parentId);

        // Existe item ATIVO com este nome nesta pasta?
        // Usado ao criar pasta e ao enviar arquivo, para avisar
        // "já existe um item com esse nome aqui" antes de gravar.
        // A comparação ignora maiúsculas e acentos por causa da
        // collation da tabela.
        boolean existsByOwnerIdAndParentIdAndNameAndDeletedAtIsNull(
                        Long ownerId, Long parentId, String name);

        // Existe item ATIVO com este nome na raiz? (parent NULL).
        // Precisa ser um método separado porque, em consulta,
        // "parent = NULL" nunca encontra nada: o correto é IS NULL,
        // e é isso que o trecho ParentIsNull do nome gera.
        boolean existsByOwnerIdAndParentIsNullAndNameAndDeletedAtIsNull(
                        Long ownerId, String name);

        // Existe OUTRO item ativo com este nome nesta pasta?
        // O IdNot exclui o próprio item da conta. Usado ao renomear
        // e ao mover: manter o mesmo nome não pode acusar conflito
        // consigo mesmo.
        boolean existsByOwnerIdAndParentIdAndNameAndDeletedAtIsNullAndIdNot(
                        Long ownerId, Long parentId, String name, Long id);

        // Existe OUTRO item ativo com este nome na raiz.
        boolean existsByOwnerIdAndParentIsNullAndNameAndDeletedAtIsNullAndIdNot(
                        Long ownerId, String name, Long id);

        // Busca por trecho do nome em todo o drive do usuário,
        // só itens ativos, em ordem alfabética.
        // Containing vira LIKE %trecho% e IgnoreCase ignora
        // maiúsculas e minúsculas.
        List<DriveItem> findByOwnerIdAndNameContainingIgnoreCaseAndDeletedAtIsNullOrderByNameAsc(
                        Long ownerId, String trecho);

        // Lista a lixeira do usuário: itens com deletedAt preenchido,
        // os excluídos mais recentemente primeiro.
        List<DriveItem> findByOwnerIdAndDeletedAtIsNotNullOrderByDeletedAtDesc(
                        Long ownerId);

        // Soma o espaço ocupado pelos arquivos do dono.
        // Entram arquivos prontos e uploads em andamento, porque
        // o tamanho do upload em andamento é a reserva de quota.
        // Arquivo na lixeira continua contando: o conteúdo ainda
        // existe no disco e só a exclusão definitiva libera espaço.
        @Query("""
                        select coalesce(sum(i.sizeBytes), 0)
                        from DriveItem i
                        where i.owner.id = :ownerId
                          and i.type = com.hudisson.localdrive.entity.DriveItemType.FILE
                          and i.status in (
                                com.hudisson.localdrive.entity.DriveItemStatus.READY,
                                com.hudisson.localdrive.entity.DriveItemStatus.UPLOADING)
                        """)
        long sumFileBytesByOwnerId(@Param("ownerId") Long ownerId);
}