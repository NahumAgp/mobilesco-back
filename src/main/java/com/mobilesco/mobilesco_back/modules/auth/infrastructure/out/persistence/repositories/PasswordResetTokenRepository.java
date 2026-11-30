package com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories;

import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.PasswordResetTokenModel;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.UsuarioModel;
import jakarta.persistence.LockModeType;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetTokenModel, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordResetTokenModel> findByTokenHash(String tokenHash);
    List<PasswordResetTokenModel> findByUserAndUsedAtIsNull(UsuarioModel user);
}
