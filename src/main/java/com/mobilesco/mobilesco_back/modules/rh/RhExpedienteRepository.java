package com.mobilesco.mobilesco_back.modules.rh;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
public interface RhExpedienteRepository extends JpaRepository<RhExpediente,Long> {
    Optional<RhExpediente> findByEmpleadoId(Long empleadoId);
}
