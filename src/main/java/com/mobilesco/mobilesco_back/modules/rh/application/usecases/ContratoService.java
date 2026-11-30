package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import static com.mobilesco.mobilesco_back.modules.rh.application.usecases.RhTexto.limpio;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.empleado.application.usecases.EmpleadoConsultaService;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoContrato;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhContrato;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhContratoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;

/** Contratos: BORRADOR (editable) → ACTIVO → FINALIZADO. Los activos y finalizados no pueden traslaparse. */
@Service
@RequiredArgsConstructor
@Transactional
public class ContratoService {
    /** Sustituye a un fin indefinido en la consulta de traslapes; LocalDate.MAX no cabe en MySQL. */
    static final LocalDate SIN_FIN = LocalDate.of(9999, 12, 31);

    private final EmpleadoConsultaService empleados;
    private final RhContratoRepository contratos;

    @Transactional(readOnly = true)
    public List<RhContrato> contratos(Long empleadoId) {
        empleados.obtener(empleadoId);
        return contratos.findByEmpleadoIdOrderByFechaInicioDesc(empleadoId);
    }

    public RhContrato crear(RhRequests.Contrato dto) {
        empleados.obtener(dto.empleadoId());
        RhContrato c = new RhContrato();
        c.setEmpleadoId(dto.empleadoId());
        c.setEstado(EstadoContrato.BORRADOR);
        aplicar(c, dto);
        return contratos.save(c);
    }

    public RhContrato actualizar(Long id, RhRequests.Contrato dto) {
        RhContrato c = buscar(id);
        if (c.getEstado() != EstadoContrato.BORRADOR) throw new ValidationException("Sólo se edita un contrato en borrador");
        if (!c.getEmpleadoId().equals(dto.empleadoId())) throw new ValidationException("No se puede reasignar el contrato a otra persona");
        aplicar(c, dto);
        return contratos.save(c);
    }

    public RhContrato activar(Long id) {
        RhContrato c = buscar(id);
        empleados.bloquear(c.getEmpleadoId());
        if (c.getEstado() != EstadoContrato.BORRADOR) throw new ValidationException("Sólo se activa un contrato en borrador");
        LocalDate fin = c.getFechaFin() == null ? SIN_FIN : c.getFechaFin();
        if (contratos.existeTraslape(c.getEmpleadoId(), EnumSet.of(EstadoContrato.ACTIVO, EstadoContrato.FINALIZADO),
                c.getFechaInicio(), fin)) {
            throw new ValidationException("Ya existe un contrato en ese periodo");
        }
        c.setEstado(EstadoContrato.ACTIVO);
        return contratos.save(c);
    }

    public RhContrato finalizar(Long id, LocalDate fechaFin) {
        RhContrato c = buscar(id);
        empleados.bloquear(c.getEmpleadoId());
        if (c.getEstado() != EstadoContrato.ACTIVO) throw new ValidationException("El contrato no está activo");
        if (fechaFin == null || fechaFin.isBefore(c.getFechaInicio())) throw new ValidationException("Fecha fin inválida");
        c.setFechaFin(fechaFin);
        c.setEstado(EstadoContrato.FINALIZADO);
        return contratos.save(c);
    }

    private RhContrato buscar(Long id) {
        return contratos.findById(id).orElseThrow(() -> new ResourceNotFoundException("Contrato no encontrado"));
    }

    private void aplicar(RhContrato c, RhRequests.Contrato dto) {
        if (dto.fechaFin() != null && dto.fechaFin().isBefore(dto.fechaInicio())) throw new ValidationException("La fecha fin precede al inicio");
        if (dto.salario() != null && dto.salario().signum() < 0) throw new ValidationException("El salario no puede ser negativo");
        c.setTipo(limpio(dto.tipo()));
        c.setFechaInicio(dto.fechaInicio());
        c.setFechaFin(dto.fechaFin());
        c.setSalario(dto.salario());
        c.setPeriodicidad(limpio(dto.periodicidad()));
        c.setNotas(limpio(dto.notas()));
    }
}
