package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import static com.mobilesco.mobilesco_back.modules.rh.application.usecases.RhTexto.limpio;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.empleado.application.usecases.EmpleadoConsultaService;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoAusencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhAusencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhFeriado;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhTipoAusencia;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhAusenciaRepository;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhFeriadoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;

/**
 * Solicitudes de ausencia: PENDIENTE → APROBADA | RECHAZADA | CANCELADA.
 * Todas las transiciones bloquean al empleado para revisar traslapes y saldo sin carreras.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class AusenciaService {
    private static final Set<EstadoAusencia> VIGENTES = EnumSet.of(EstadoAusencia.PENDIENTE, EstadoAusencia.APROBADA);

    private final EmpleadoConsultaService empleados;
    private final CatalogoAusenciaService catalogo;
    private final SaldoService saldos;
    private final RhAusenciaRepository ausencias;
    private final RhFeriadoRepository feriados;

    @Transactional(readOnly = true)
    public List<RhAusencia> ausencias(Long empleadoId) {
        empleados.obtener(empleadoId);
        return ausencias.findByEmpleadoIdOrderByFechaRegistroDesc(empleadoId);
    }

    @Transactional(readOnly = true)
    public Page<RhAusencia> ausencias(Long empleadoId, Pageable pageable) {
        empleados.obtener(empleadoId);
        return ausencias.findByEmpleadoIdOrderByFechaRegistroDesc(empleadoId, pageable);
    }

    @Transactional(readOnly = true)
    public List<RhAusencia> pendientes() {
        return ausencias.findByEstadoOrderByFechaRegistroDesc(EstadoAusencia.PENDIENTE);
    }

    public RhAusencia solicitar(Long empleadoId, RhRequests.Ausencia dto, String actor) {
        EmpleadoModel e = empleados.bloquear(empleadoId);
        if (!Boolean.TRUE.equals(e.getActivo())) throw new ValidationException("El empleado está inactivo");
        RhTipoAusencia t = catalogo.tipoActivo(dto.tipoId());
        BigDecimal dias = diasAusencia(dto.desde(), dto.hasta(), t.isDiasNaturales());
        if (t.isRequiereSaldo() && dto.desde().getYear() != dto.hasta().getYear()) {
            throw new ValidationException("Divide la solicitud entre ejercicios para revisar el saldo");
        }
        if (ausencias.existeTraslape(empleadoId, VIGENTES, dto.desde(), dto.hasta())) {
            throw new ValidationException("Ya existe una ausencia pendiente o aprobada en esas fechas");
        }
        RhAusencia a = new RhAusencia();
        a.setEmpleadoId(empleadoId);
        a.setTipoId(t.getId());
        a.setDesde(dto.desde());
        a.setHasta(dto.hasta());
        a.setDias(dias);
        a.setEstado(EstadoAusencia.PENDIENTE);
        a.setMotivo(limpio(dto.motivo()));
        a.setCreadoPor(actor);
        return ausencias.save(a);
    }

    public RhAusencia resolver(Long id, RhRequests.Decision dto, String actor) {
        RhAusencia a = buscar(id);
        empleados.bloquear(a.getEmpleadoId());
        if (a.getEstado() != EstadoAusencia.PENDIENTE) throw new ValidationException("La solicitud ya fue resuelta");
        EstadoAusencia destino = RhTexto.aEnum(dto.estado(), EstadoAusencia::valueOf, "Resolución inválida");
        if (destino != EstadoAusencia.APROBADA && destino != EstadoAusencia.RECHAZADA) throw new ValidationException("Resolución inválida");
        RhTipoAusencia t = catalogo.tipo(a.getTipoId());
        if (destino == EstadoAusencia.APROBADA && t.isRequiereSaldo()
                && saldos.saldo(a.getEmpleadoId(), a.getTipoId(), a.getDesde().getYear()).compareTo(a.getDias()) < 0) {
            throw new ValidationException("Saldo de días insuficiente");
        }
        a.setEstado(destino);
        a.setComentarioResolucion(limpio(dto.comentario()));
        a.setResueltoPor(actor);
        a.setFechaResolucion(LocalDateTime.now());
        return ausencias.save(a);
    }

    /**
     * La persona sólo cancela sus solicitudes pendientes; quien gestiona puede cancelar
     * también una aprobada (por ejemplo, si la persona regresó antes).
     */
    public RhAusencia cancelar(Long id, String actor, boolean gestor) {
        RhAusencia a = buscar(id);
        empleados.bloquear(a.getEmpleadoId());
        if (!gestor && !empleados.delUsuario(actor).getId().equals(a.getEmpleadoId())) {
            throw new ValidationException("No puedes cancelar la solicitud de otro empleado");
        }
        boolean cancelable = a.getEstado() == EstadoAusencia.PENDIENTE || (gestor && a.getEstado() == EstadoAusencia.APROBADA);
        if (!cancelable) throw new ValidationException("La solicitud ya no puede cancelarse");
        a.setEstado(EstadoAusencia.CANCELADA);
        a.setResueltoPor(actor);
        a.setFechaResolucion(LocalDateTime.now());
        return ausencias.save(a);
    }

    private RhAusencia buscar(Long id) {
        return ausencias.findById(id).orElseThrow(() -> new ResourceNotFoundException("Solicitud no encontrada"));
    }

    /** Días naturales, o hábiles (lunes a viernes sin feriados configurados). */
    private BigDecimal diasAusencia(LocalDate desde, LocalDate hasta, boolean naturales) {
        if (desde == null || hasta == null || hasta.isBefore(desde) || ChronoUnit.DAYS.between(desde, hasta) > 366) {
            throw new ValidationException("El rango de fechas debe ser válido y no superar un año");
        }
        Set<LocalDate> festivos = naturales ? Set.of()
                : feriados.findByFechaBetween(desde, hasta).stream().map(RhFeriado::getFecha).collect(Collectors.toSet());
        long dias = desde.datesUntil(hasta.plusDays(1))
                .filter(d -> naturales || (d.getDayOfWeek() != DayOfWeek.SATURDAY
                        && d.getDayOfWeek() != DayOfWeek.SUNDAY && !festivos.contains(d)))
                .count();
        if (dias == 0) throw new ValidationException("El periodo no contiene días hábiles");
        return BigDecimal.valueOf(dias).setScale(2);
    }
}
