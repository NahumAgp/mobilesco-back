package com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhExpediente;

public interface RhExpedienteRepository extends JpaRepository<RhExpediente, Long> {
    Optional<RhExpediente> findByEmpleadoId(Long empleadoId);
}
