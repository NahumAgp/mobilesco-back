package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.empleado.application.usecases.EmpleadoConsultaService;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoAusencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoEvaluacion;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoVacante;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhResponses;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhAusenciaRepository;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhEvaluacionRepository;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhVacanteRepository;

import lombok.RequiredArgsConstructor;

/** Indicadores del tablero de RH, calculados con conteos en la base de datos. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RhResumenService {
    private final EmpleadoConsultaService empleados;
    private final RhAusenciaRepository ausencias;
    private final RhVacanteRepository vacantes;
    private final RhEvaluacionRepository evaluaciones;

    public RhResponses.Resumen resumen() {
        return new RhResponses.Resumen(
                empleados.contarActivos(),
                ausencias.countByEstado(EstadoAusencia.PENDIENTE),
                vacantes.countByEstado(EstadoVacante.ABIERTA),
                evaluaciones.countByEstado(EstadoEvaluacion.BORRADOR));
    }
}
