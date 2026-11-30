package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import static com.mobilesco.mobilesco_back.modules.rh.application.usecases.RhTexto.limpio;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.empleado.application.usecases.EmpleadoConsultaService;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.OrigenAsistencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhAsistencia;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhAsistenciaRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;

/** Registro de entrada y salida desde la cuenta propia, y corrección justificada por RH. */
@Service
@RequiredArgsConstructor
@Transactional
public class AsistenciaService {
    private final EmpleadoConsultaService empleados;
    private final RhAsistenciaRepository asistencias;

    @Transactional(readOnly = true)
    public Page<RhAsistencia> asistencias(Long empleadoId, Pageable pageable) {
        empleados.obtener(empleadoId);
        return asistencias.findByEmpleadoIdOrderByEntradaDesc(empleadoId, pageable);
    }

    /** Registros con entrada a partir de la fecha indicada, del más reciente al más antiguo. */
    @Transactional(readOnly = true)
    public List<RhAsistencia> desde(Long empleadoId, LocalDateTime desde) {
        return asistencias.findByEmpleadoIdAndEntradaGreaterThanEqualOrderByEntradaDesc(empleadoId, desde);
    }

    public RhAsistencia marcarEntrada(String actor) {
        Long id = empleados.delUsuario(actor).getId();
        if (!Boolean.TRUE.equals(empleados.bloquear(id).getActivo())) throw new ValidationException("El empleado está inactivo");
        if (asistencias.findFirstByEmpleadoIdAndSalidaIsNullOrderByEntradaDesc(id).isPresent()) {
            throw new ValidationException("Ya hay una entrada sin salida");
        }
        RhAsistencia a = new RhAsistencia();
        a.setEmpleadoId(id);
        a.setEntrada(LocalDateTime.now());
        a.setOrigen(OrigenAsistencia.USUARIO);
        a.setRegistradoPor(actor);
        return asistencias.save(a);
    }

    public RhAsistencia marcarSalida(String actor) {
        Long id = empleados.delUsuario(actor).getId();
        empleados.bloquear(id);
        RhAsistencia a = asistencias.findFirstByEmpleadoIdAndSalidaIsNullOrderByEntradaDesc(id)
                .orElseThrow(() -> new ValidationException("No hay una entrada abierta"));
        LocalDateTime salida = LocalDateTime.now();
        if (!salida.isAfter(a.getEntrada())) salida = a.getEntrada().plusNanos(1);
        a.setSalida(salida);
        return asistencias.save(a);
    }

    public RhAsistencia corregir(Long id, LocalDateTime entrada, LocalDateTime salida, String nota, String actor) {
        RhAsistencia a = asistencias.findById(id).orElseThrow(() -> new ResourceNotFoundException("Asistencia no encontrada"));
        empleados.bloquear(a.getEmpleadoId());
        if (entrada == null || salida == null || !salida.isAfter(entrada)) throw new ValidationException("Entrada y salida inválidas");
        if (limpio(nota) == null) throw new ValidationException("La corrección necesita una justificación");
        if (asistencias.existeTraslape(a.getEmpleadoId(), id, entrada, salida)) {
            throw new ValidationException("La asistencia se superpone con otro registro");
        }
        a.setEntrada(entrada);
        a.setSalida(salida);
        a.setOrigen(OrigenAsistencia.CORRECCION);
        a.setNota(limpio(nota));
        a.setRegistradoPor(actor);
        return asistencias.save(a);
    }
}
