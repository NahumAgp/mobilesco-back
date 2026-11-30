package com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.empleado.infrastructure.out.persistence.repositories.EmpleadoRepository;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoAusencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoContrato;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.OrigenAsistencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhAsignacion;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhAsistencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhAusencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhContrato;

/** Verifica las consultas de RH contra el esquema real (migraciones Flyway en H2 modo MySQL). */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class RhConsultasRepositoryTest {
    @Autowired EmpleadoRepository empleados;
    @Autowired RhTipoAusenciaRepository tipos;
    @Autowired RhAusenciaRepository ausencias;
    @Autowired RhAsignacionRepository asignaciones;
    @Autowired RhContratoRepository contratos;
    @Autowired RhAsistenciaRepository asistencias;

    private Long empleadoId;
    private Long vacacionesId;

    @BeforeEach
    void datos() {
        empleadoId = empleados.save(EmpleadoModel.builder().nombre("Ana").apellidoPaterno("Prueba RH").activo(true).build()).getId();
        // V31 siembra VACACIONES, ENFERMEDAD y PERMISO.
        vacacionesId = tipos.findAllByOrderByIdAsc().stream()
                .filter(t -> t.getCodigo().equals("VACACIONES")).findFirst().orElseThrow().getId();
    }

    private void ausencia(LocalDate desde, LocalDate hasta, String dias, EstadoAusencia estado) {
        RhAusencia a = new RhAusencia();
        a.setEmpleadoId(empleadoId); a.setTipoId(vacacionesId); a.setDesde(desde); a.setHasta(hasta);
        a.setDias(new BigDecimal(dias)); a.setEstado(estado); a.setCreadoPor("prueba");
        ausencias.save(a);
    }

    @Test
    void traslapeDeAusenciasSoloConsideraEstadosVigentesYBordesInclusivos() {
        ausencia(LocalDate.of(2026, 3, 10), LocalDate.of(2026, 3, 12), "3", EstadoAusencia.APROBADA);
        ausencia(LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 3), "3", EstadoAusencia.RECHAZADA);
        var vigentes = EnumSet.of(EstadoAusencia.PENDIENTE, EstadoAusencia.APROBADA);

        assertThat(ausencias.existeTraslape(empleadoId, vigentes, LocalDate.of(2026, 3, 12), LocalDate.of(2026, 3, 15))).isTrue();
        assertThat(ausencias.existeTraslape(empleadoId, vigentes, LocalDate.of(2026, 3, 13), LocalDate.of(2026, 3, 15))).isFalse();
        assertThat(ausencias.existeTraslape(empleadoId, vigentes, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 3))).isFalse();
    }

    @Test
    void saldoSumaAsignacionesDelEjercicioYAusenciasAprobadasQueIniciaronEnEl() {
        for (String dias : new String[] {"10.00", "2.50"}) {
            RhAsignacion a = new RhAsignacion();
            a.setEmpleadoId(empleadoId); a.setTipoId(vacacionesId); a.setEjercicio(2026);
            a.setDias(new BigDecimal(dias)); a.setCreadoPor("prueba");
            asignaciones.save(a);
        }
        ausencia(LocalDate.of(2026, 5, 4), LocalDate.of(2026, 5, 6), "3", EstadoAusencia.APROBADA);
        ausencia(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 1), "1", EstadoAusencia.PENDIENTE);
        ausencia(LocalDate.of(2025, 12, 1), LocalDate.of(2025, 12, 1), "1", EstadoAusencia.APROBADA);

        assertThat(asignaciones.sumarDias(empleadoId, vacacionesId, 2026)).isEqualByComparingTo("12.50");
        assertThat(asignaciones.sumarDias(empleadoId, vacacionesId, 2027)).isEqualByComparingTo("0");
        assertThat(ausencias.sumarDias(empleadoId, vacacionesId, EstadoAusencia.APROBADA,
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))).isEqualByComparingTo("3");
        assertThat(ausencias.countByEstado(EstadoAusencia.PENDIENTE)).isGreaterThanOrEqualTo(1);
        assertThat(ausencias.existsByTipoId(vacacionesId)).isTrue();
    }

    @Test
    void traslapeDeContratosTrataElFinNuloComoIndefinido() {
        RhContrato vigente = new RhContrato();
        vigente.setEmpleadoId(empleadoId); vigente.setTipo("INDEFINIDO"); vigente.setEstado(EstadoContrato.ACTIVO);
        vigente.setFechaInicio(LocalDate.of(2026, 1, 1));
        contratos.save(vigente);
        var estados = EnumSet.of(EstadoContrato.ACTIVO, EstadoContrato.FINALIZADO);

        assertThat(contratos.existeTraslape(empleadoId, estados, LocalDate.of(2030, 1, 1), LocalDate.of(9999, 12, 31))).isTrue();
        assertThat(contratos.existeTraslape(empleadoId, estados, LocalDate.of(2025, 1, 1), LocalDate.of(2025, 12, 31))).isFalse();
    }

    @Test
    void traslapeDeAsistenciaExcluyeElPropioRegistroYConsideraAbiertos() {
        RhAsistencia turno = new RhAsistencia();
        turno.setEmpleadoId(empleadoId); turno.setOrigen(OrigenAsistencia.USUARIO); turno.setRegistradoPor("prueba");
        turno.setEntrada(LocalDateTime.of(2026, 11, 20, 8, 0)); turno.setSalida(LocalDateTime.of(2026, 11, 20, 17, 0));
        Long turnoId = asistencias.save(turno).getId();
        RhAsistencia abierta = new RhAsistencia();
        abierta.setEmpleadoId(empleadoId); abierta.setOrigen(OrigenAsistencia.USUARIO); abierta.setRegistradoPor("prueba");
        abierta.setEntrada(LocalDateTime.of(2026, 11, 21, 8, 0));
        Long abiertaId = asistencias.save(abierta).getId();

        assertThat(asistencias.existeTraslape(empleadoId, turnoId,
                LocalDateTime.of(2026, 11, 20, 7, 0), LocalDateTime.of(2026, 11, 20, 18, 0))).isFalse();
        assertThat(asistencias.existeTraslape(empleadoId, abiertaId,
                LocalDateTime.of(2026, 11, 20, 16, 0), LocalDateTime.of(2026, 11, 20, 18, 0))).isTrue();
        assertThat(asistencias.existeTraslape(empleadoId, turnoId,
                LocalDateTime.of(2026, 11, 25, 8, 0), LocalDateTime.of(2026, 11, 25, 9, 0))).isTrue();
        assertThat(asistencias.findByEmpleadoIdOrderByEntradaDesc(empleadoId, PageRequest.of(0, 1)).getContent())
                .extracting(RhAsistencia::getId).containsExactly(abiertaId);
    }
}
