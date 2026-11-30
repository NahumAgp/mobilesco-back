package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import static com.mobilesco.mobilesco_back.modules.rh.application.usecases.RhTexto.limpio;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.empleado.application.usecases.EmpleadoConsultaService;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhExpediente;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhExpedienteRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;

/** Directorio del equipo y expediente laboral (puesto, ingreso, jefatura, contacto de emergencia). */
@Service
@RequiredArgsConstructor
@Transactional
public class ExpedienteService {
    private final EmpleadoConsultaService empleados;
    private final RhExpedienteRepository expedientes;

    @Transactional(readOnly = true)
    public List<EmpleadoModel> equipo() {
        return empleados.listarTodos();
    }

    @Transactional(readOnly = true)
    public List<RhExpediente> expedientes() {
        return expedientes.findAll();
    }

    /** Expediente del empleado; si aún no existe, devuelve uno vacío sin guardarlo. */
    @Transactional(readOnly = true)
    public RhExpediente expediente(Long empleadoId) {
        empleados.obtener(empleadoId);
        return expedientes.findByEmpleadoId(empleadoId).orElseGet(() -> {
            RhExpediente nuevo = new RhExpediente();
            nuevo.setEmpleadoId(empleadoId);
            return nuevo;
        });
    }

    public RhExpediente guardar(Long empleadoId, RhRequests.Expediente dto) {
        empleados.obtener(empleadoId);
        if (dto.jefeId() != null) {
            if (dto.jefeId().equals(empleadoId)) throw new ValidationException("El empleado no puede ser su propio jefe");
            empleados.obtener(dto.jefeId());
        }
        RhExpediente e = expediente(empleadoId);
        e.setJefeId(dto.jefeId());
        e.setPuesto(limpio(dto.puesto()));
        e.setFechaIngreso(dto.fechaIngreso());
        e.setContactoEmergencia(limpio(dto.contactoEmergencia()));
        e.setTelefonoEmergencia(limpio(dto.telefonoEmergencia()));
        e.setNotas(limpio(dto.notas()));
        return expedientes.save(e);
    }
}
