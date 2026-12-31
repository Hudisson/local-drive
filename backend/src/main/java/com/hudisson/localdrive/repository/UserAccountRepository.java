package com.hudisson.localdrive.repository;

import com.hudisson.localdrive.entity.UserAccount;

import jakarta.persistence.LockModeType;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserAccountRepository extends JpaRepository<UserAccount, Long> {

    Optional<UserAccount> findByEmail(String email);

    boolean existsByEmail(String email);

    // Busca o usuário travando a linha dele no banco até o
    // fim da transação. É a trava que impede dois uploads
    // simultâneos de conferirem a quota ao mesmo tempo e
    // os dois passarem estourando o limite.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UserAccount u where u.id = :id")
    Optional<UserAccount> findByIdForUpdate(@Param("id") Long id);
}
