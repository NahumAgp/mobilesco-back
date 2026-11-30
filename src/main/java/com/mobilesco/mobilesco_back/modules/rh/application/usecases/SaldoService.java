package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import static com.mobilesco.mobilesco_back.modules.rh.application.usecases.RhTexto.limpio;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.empleado.application.usecases.EmpleadoConsultaService;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoAusencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhAsignacion;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhResponses;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhAsignacionRepository;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhAusenciaRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;

/** Asignaciones de días y saldo disponible por tipo y ejercicio (año calendario de inicio de la ausencia). */
@Service
@RequiredArgsConstructor
@Transactional
public class SaldoService {
    private final EmpleadoConsultaService empleados;
    private final CatalogoAusenciaService catalogo;
    private final RhAsignacionRepository asignaciones;
    private final RhAusenciaRepository ausencias;

    @Transactional(readOnly = true)
    public List<RhAsignacion> asignaciones(Long empleadoId) {
        empleados.obtener(empleadoId);
        return asignaciones.findByEmpleadoIdOrderByFechaRegistroDesc(empleadoId);
    }

    public RhAsignacion asignar(RhRequests.Asignacion dto, String actor) {
        empleados.obtener(dto.empleadoId());
        if (!catalogo.tipoActivo(dto.tipoId()).isRequiereSaldo()) throw new ValidationException("Este tipo no utiliza asignaciones de días");
        if (dto.dias().signum() <= 0) throw new ValidationException("Los días deben ser positivos");
        RhAsignacion a = new RhAsignacion();
        a.setEmpleadoId(dto.empleadoId());
        a.setTipoId(dto.tipoId());
        a.setEjercicio(dto.ejercicio());
        a.setDias(dto.dias().setScale(2, RoundingMode.HALF_UP));
        a.setMotivo(limpio(dto.motivo()));
        a.setCreadoPor(actor);
        return asignaciones.save(a);
    }

    /** Días concedidos menos días aprobados del ejercicio. */
    @Transactional(readOnly = true)
    public BigDecimal saldo(Long empleadoId, Long tipoId, int ejercicio) {
        BigDecimal concedidos = asignaciones.sumarDias(empleadoId, tipoId, ejercicio);
        BigDecimal usados = ausencias.sumarDias(empleadoId, tipoId, EstadoAusencia.APROBADA,
                LocalDate.of(ejercicio, 1, 1), LocalDate.of(ejercicio, 12, 31));
        return concedidos.subtract(usados);
    }

    @Transactional(readOnly = true)
    public List<RhResponses.Saldo> saldos(Long empleadoId, int ejercicio) {
        empleados.obtener(empleadoId);
        return catalogo.tiposActivos().stream()
                .map(t -> new RhResponses.Saldo(t.getId(), t.getNombre(), t.isRequiereSaldo(),
                        t.isRequiereSaldo() ? saldo(empleadoId, t.getId(), ejercicio) : null))
                .toList();
    }
}
