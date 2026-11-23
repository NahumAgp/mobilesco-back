package com.mobilesco.mobilesco_back.modules.rh;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.areatrabajo.infrastructure.out.persistence.repositories.AreaTrabajoRepository;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.UsuarioModel;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.empleado.infrastructure.out.persistence.repositories.EmpleadoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@ExtendWith(MockitoExtension.class)
class RhServiceTest {
    @Mock EmpleadoRepository empleados;
    @Mock UsuarioRepository usuarios;
    @Mock AreaTrabajoRepository areas;
    @Mock RhExpedienteRepository expedientes;
    @Mock RhContratoRepository contratos;
    @Mock RhTipoAusenciaRepository tipos;
    @Mock RhAsignacionRepository asignaciones;
    @Mock RhAusenciaRepository ausencias;
    @Mock RhAsistenciaRepository asistencias;
    @Mock RhFeriadoRepository feriados;
    @Mock RhVacanteRepository vacantes;
    @Mock RhCandidaturaRepository candidaturas;
    @Mock RhEvaluacionRepository evaluaciones;
    @InjectMocks RhService service;

    private EmpleadoModel empleado(){return EmpleadoModel.builder().id(1L).nombre("Ana").apellidoPaterno("López").activo(true).build();}
    private RhTipoAusencia vacaciones(){
        RhTipoAusencia t=new RhTipoAusencia();t.setId(2L);t.setNombre("Vacaciones");t.setActivo(true);t.setRequiereSaldo(true);return t;
    }

    @Test void calculaDiasHabilesSinFeriadosYRechazaTraslapes(){
        when(empleados.findByIdForUpdate(1L)).thenReturn(Optional.of(empleado()));
        when(tipos.findById(2L)).thenReturn(Optional.of(vacaciones()));
        RhFeriado festivo=new RhFeriado();festivo.setFecha(LocalDate.of(2026,11,23));
        when(feriados.findByFechaBetween(LocalDate.of(2026,11,20),LocalDate.of(2026,11,24))).thenReturn(List.of(festivo));
        var registro=new AtomicReference<RhAusencia>();
        when(ausencias.findByEmpleadoIdOrderByFechaRegistroDesc(1L))
            .thenAnswer(i->registro.get()==null?List.of():List.of(registro.get()));
        when(ausencias.save(any())).thenAnswer(i->{RhAusencia a=i.getArgument(0);registro.set(a);return a;});
        var request=new RhRequests.Ausencia(2L,LocalDate.of(2026,11,20),LocalDate.of(2026,11,24),"Vacaciones");

        RhAusencia creada=service.solicitar(1L,request,"ana@empresa.mx");

        assertThat(creada.getDias()).isEqualByComparingTo("2.00");
        assertThat(creada.getEstado()).isEqualTo("PENDIENTE");
        assertThatThrownBy(()->service.solicitar(1L,request,"ana@empresa.mx"))
            .isInstanceOf(ValidationException.class).hasMessageContaining("Ya existe una ausencia");
        verify(ausencias,times(1)).save(any());
    }

    @Test void aprobacionRevisaSaldoYNoPermiteResolverDosVeces(){
        RhAusencia solicitud=new RhAusencia();solicitud.setId(8L);solicitud.setEmpleadoId(1L);
        solicitud.setTipoId(2L);solicitud.setDesde(LocalDate.of(2026,11,20));
        solicitud.setHasta(LocalDate.of(2026,11,24));solicitud.setDias(new BigDecimal("3.00"));
        solicitud.setEstado("PENDIENTE");
        when(ausencias.findById(8L)).thenReturn(Optional.of(solicitud));
        when(empleados.findByIdForUpdate(1L)).thenReturn(Optional.of(empleado()));
        when(tipos.findById(2L)).thenReturn(Optional.of(vacaciones()));
        when(ausencias.findByEmpleadoIdOrderByFechaRegistroDesc(1L)).thenReturn(List.of(solicitud));
        RhAsignacion cupo=new RhAsignacion();cupo.setEmpleadoId(1L);cupo.setTipoId(2L);cupo.setEjercicio(2026);cupo.setDias(new BigDecimal("2.00"));
        when(asignaciones.findByEmpleadoIdOrderByFechaRegistroDesc(1L)).thenReturn(List.of(cupo));
        var decision=new RhRequests.Decision("APROBADA",null);

        assertThatThrownBy(()->service.resolver(8L,decision,"rh@empresa.mx"))
            .isInstanceOf(ValidationException.class).hasMessageContaining("Saldo");
        cupo.setDias(new BigDecimal("4.00"));
        when(ausencias.save(any())).thenAnswer(i->i.getArgument(0));
        assertThat(service.resolver(8L,decision,"rh@empresa.mx").getEstado()).isEqualTo("APROBADA");
        assertThatThrownBy(()->service.resolver(8L,decision,"rh@empresa.mx"))
            .isInstanceOf(ValidationException.class).hasMessageContaining("ya fue resuelta");
        verify(ausencias,times(1)).save(any());
    }

    @Test void asistenciaRechazaEntradaDuplicadaYExigeSalidaAbierta(){
        EmpleadoModel empleado=empleado();UsuarioModel usuario=new UsuarioModel();usuario.setEmpleado(empleado);
        when(usuarios.findOneByEmail("ana@empresa.mx")).thenReturn(Optional.of(usuario));
        when(empleados.findById(1L)).thenReturn(Optional.of(empleado));
        when(empleados.findByIdForUpdate(1L)).thenReturn(Optional.of(empleado));
        AtomicReference<RhAsistencia> abierta=new AtomicReference<>();
        when(asistencias.findFirstByEmpleadoIdAndSalidaIsNullOrderByEntradaDesc(1L))
            .thenAnswer(i->Optional.ofNullable(abierta.get()));
        when(asistencias.save(any())).thenAnswer(i->{RhAsistencia a=i.getArgument(0);abierta.set(a);return a;});

        service.marcarEntrada("ana@empresa.mx");
        assertThatThrownBy(()->service.marcarEntrada("ana@empresa.mx"))
            .isInstanceOf(ValidationException.class).hasMessageContaining("entrada sin salida");
        service.marcarSalida("ana@empresa.mx");
        assertThat(abierta.get().getSalida()).isAfter(abierta.get().getEntrada());
        verify(asistencias,times(2)).save(any());
    }

    @Test void contratoFinalizadoBloqueaPeriodosSuperpuestos(){
        RhContrato borrador=new RhContrato();borrador.setId(10L);borrador.setEmpleadoId(1L);
        borrador.setEstado("BORRADOR");borrador.setFechaInicio(LocalDate.of(2026,6,1));
        RhContrato anterior=new RhContrato();anterior.setId(9L);anterior.setEmpleadoId(1L);
        anterior.setEstado("FINALIZADO");anterior.setFechaInicio(LocalDate.of(2026,1,1));
        anterior.setFechaFin(LocalDate.of(2026,6,30));
        when(contratos.findById(10L)).thenReturn(Optional.of(borrador));
        when(empleados.findByIdForUpdate(1L)).thenReturn(Optional.of(empleado()));
        when(contratos.findByEmpleadoIdOrderByFechaInicioDesc(1L)).thenReturn(List.of(borrador,anterior));

        assertThatThrownBy(()->service.activarContrato(10L))
            .isInstanceOf(ValidationException.class).hasMessageContaining("contrato en ese periodo");
        verify(contratos,never()).save(any());
    }

    @Test void solicitudExistenteSeResuelveAunqueSuTipoEsteDesactivado(){
        RhAusencia solicitud=new RhAusencia();solicitud.setId(12L);solicitud.setEmpleadoId(1L);
        solicitud.setTipoId(3L);solicitud.setEstado("PENDIENTE");
        RhTipoAusencia tipo=new RhTipoAusencia();tipo.setId(3L);tipo.setActivo(false);
        when(ausencias.findById(12L)).thenReturn(Optional.of(solicitud));
        when(empleados.findByIdForUpdate(1L)).thenReturn(Optional.of(empleado()));
        when(tipos.findById(3L)).thenReturn(Optional.of(tipo));
        when(ausencias.save(any())).thenAnswer(i->i.getArgument(0));

        assertThat(service.resolver(12L,new RhRequests.Decision("RECHAZADA",null),"rh@empresa.mx").getEstado())
            .isEqualTo("RECHAZADA");
    }
}
