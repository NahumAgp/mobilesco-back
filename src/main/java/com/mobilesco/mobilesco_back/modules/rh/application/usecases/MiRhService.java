package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.empleado.application.usecases.EmpleadoConsultaService;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhAsistencia;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhResponses;

import lombok.RequiredArgsConstructor;

/** Autogestión: lo que la persona autenticada puede ver de su propio expediente. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MiRhService {
    /** /me sólo trae la asistencia reciente; el historial completo se pagina en /me/asistencias. */
    static final int DIAS_ASISTENCIA_RECIENTE = 60;

    private final EmpleadoConsultaService empleados;
    private final ExpedienteService expedientes;
    private final ContratoService contratos;
    private final SaldoService saldos;
    private final AusenciaService ausencias;
    private final AsistenciaService asistencias;
    private final EvaluacionService evaluaciones;

    public EmpleadoModel miEmpleado(String email) {
        return empleados.delUsuario(email);
    }

    public RhResponses.MiRh miRh(String email) {
        EmpleadoModel e = miEmpleado(email);
        Long id = e.getId();
        LocalDateTime desde = LocalDate.now().minusDays(DIAS_ASISTENCIA_RECIENTE).atStartOfDay();
        return new RhResponses.MiRh(
                id,
                e.getNombre() + " " + e.getApellidoPaterno(),
                RhResponses.DatosLaborales.de(expedientes.expediente(id)),
                contratos.contratos(id).stream().map(RhResponses.Contrato::de).toList(),
                saldos.saldos(id, LocalDate.now().getYear()),
                ausencias.ausencias(id).stream().map(RhResponses.Ausencia::de).toList(),
                asistencias.desde(id, desde).stream().map(RhResponses.Asistencia::de).toList(),
                evaluaciones.finalizadas(id).stream().map(RhResponses.Evaluacion::de).toList());
    }

    public Page<RhAsistencia> misAsistencias(String email, Pageable pageable) {
        return asistencias.asistencias(miEmpleado(email).getId(), pageable);
    }
}
