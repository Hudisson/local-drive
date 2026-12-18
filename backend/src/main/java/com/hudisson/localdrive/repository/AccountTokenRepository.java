package com.hudisson.localdrive.repository;

import com.hudisson.localdrive.entity.AccountToken;
import com.hudisson.localdrive.entity.TokenPurpose;
import com.hudisson.localdrive.entity.UserAccount;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountTokenRepository extends JpaRepository<AccountToken, Long> {

    Optional<AccountToken> findByTokenHashAndPurpose(String tokenHash, TokenPurpose purpose);

    Optional<AccountToken> findFirstByUserAndPurposeOrderByCreatedAtDesc(UserAccount user, TokenPurpose purpose);

    @Modifying
    @Query("update AccountToken t set t.usedAt = :now "
            + "where t.user = :user and t.purpose = :purpose and t.usedAt is null")
    void invalidatePending(@Param("user") UserAccount user, @Param("purpose") TokenPurpose purpose,
            @Param("now") java.time.Instant now);
}
