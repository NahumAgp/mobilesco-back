package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.empleado.application.usecases.EmpleadoConsultaService;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoAusencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhAusencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhFeriado;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhTipoAusencia;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhAusenciaRepository;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhFeriadoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@ExtendWith(MockitoExtension.class)
class AusenciaServiceTest {
    @Mock EmpleadoConsultaService empleados;
    @Mock CatalogoAusenciaService catalogo;
    @Mock SaldoService saldos;
    @Mock RhAusenciaRepository ausencias;
    @Mock RhFeriadoRepository feriados;
    @InjectMocks AusenciaService service;

    private static EmpleadoModel empleado(boolean activo) {
        return EmpleadoModel.builder().id(1L).nombre("Ana").apellidoPaterno("López").activo(activo).build();
    }

    private static RhTipoAusencia vacaciones() {
        RhTipoAusencia t = new RhTipoAusencia();
        t.setId(2L); t.setNombre("Vacaciones"); t.setActivo(true); t.setRequiereSaldo(true);
        return t;
    }

    private static RhAusencia pendiente(Long id, Long tipoId, String dias) {
        RhAusencia a = new RhAusencia();
        a.setId(id); a.setEmpleadoId(1L); a.setTipoId(tipoId);
        a.setDesde(LocalDate.of(2026, 11, 20)); a.setHasta(LocalDate.of(2026, 11, 24));
        a.setDias(new BigDecimal(dias)); a.setEstado(EstadoAusencia.PENDIENTE);
        return a;
    }

    @Test
    void calculaDiasHabilesSinFinDeSemanaNiFeriados() {
        when(empleados.bloquear(1L)).thenReturn(empleado(true));
        when(catalogo.tipoActivo(2L)).thenReturn(vacaciones());
        RhFeriado festivo = new RhFeriado();
        festivo.setFecha(LocalDate.of(2026, 11, 23));
        when(feriados.findByFechaBetween(any(), any())).thenReturn(List.of(festivo));
        when(ausencias.save(any())).thenAnswer(i -> i.getArgument(0));

        // Vie 20 al mar 24 de noviembre de 2026: vie, lun (feriado) y mar → 2 días hábiles.
        RhAusencia creada = service.solicitar(1L,
                new RhRequests.Ausencia(2L, LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 24), "Viaje"), "ana@empresa.mx");

        assertThat(creada.getDias()).isEqualByComparingTo("2.00");
        assertThat(creada.getEstado()).isEqualTo(EstadoAusencia.PENDIENTE);
        assertThat(creada.getCreadoPor()).isEqualTo("ana@empresa.mx");
    }

    @Test
    void rechazaSolicitudQueSeTraslapaConOtraVigente() {
        when(empleados.bloquear(1L)).thenReturn(empleado(true));
        when(catalogo.tipoActivo(2L)).thenReturn(vacaciones());
        when(ausencias.existeTraslape(eq(1L), argThat(s -> s.contains(EstadoAusencia.PENDIENTE) && s.contains(EstadoAusencia.APROBADA)),
                any(), any())).thenReturn(true);

        assertThatThrownBy(() -> service.solicitar(1L,
                new RhRequests.Ausencia(2L, LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 20), null), "ana@empresa.mx"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Ya existe una ausencia");
        verify(ausencias, never()).save(any());
    }

    @Test
    void rechazaSolicitudDeEmpleadoInactivo() {
        when(empleados.bloquear(1L)).thenReturn(empleado(false));

        assertThatThrownBy(() -> service.solicitar(1L,
                new RhRequests.Ausencia(2L, LocalDate.of(2026, 11, 20), LocalDate.of(2026, 11, 20), null), "rh@empresa.mx"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("inactivo");
    }

    @Test
    void conSaldoExigeDividirEntreEjercicios() {
        when(empleados.bloquear(1L)).thenReturn(empleado(true));
        when(catalogo.tipoActivo(2L)).thenReturn(vacaciones());

        assertThatThrownBy(() -> service.solicitar(1L,
                new RhRequests.Ausencia(2L, LocalDate.of(2026, 12, 30), LocalDate.of(2027, 1, 4), null), "ana@empresa.mx"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("ejercicios");
    }

    @Test
    void aprobacionRevisaSaldoYNoPermiteResolverDosVeces() {
        RhAusencia solicitud = pendiente(8L, 2L, "3.00");
        when(ausencias.findById(8L)).thenReturn(Optional.of(solicitud));
        when(catalogo.tipo(2L)).thenReturn(vacaciones());
        when(saldos.saldo(1L, 2L, 2026)).thenReturn(new BigDecimal("2.00"), new BigDecimal("4.00"));
        var decision = new RhRequests.Decision("aprobada", null);

        assertThatThrownBy(() -> service.resolver(8L, decision, "rh@empresa.mx"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Saldo");

        when(ausencias.save(any())).thenAnswer(i -> i.getArgument(0));
        RhAusencia aprobada = service.resolver(8L, decision, "rh@empresa.mx");
        assertThat(aprobada.getEstado()).isEqualTo(EstadoAusencia.APROBADA);
        assertThat(aprobada.getResueltoPor()).isEqualTo("rh@empresa.mx");

        assertThatThrownBy(() -> service.resolver(8L, decision, "rh@empresa.mx"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("ya fue resuelta");
        verify(ausencias, times(1)).save(any());
        verify(empleados, times(3)).bloquear(1L);
    }

    @Test
    void solicitudExistenteSeResuelveAunqueSuTipoEsteDesactivado() {
        RhTipoAusencia inactivo = new RhTipoAusencia();
        inactivo.setId(3L); inactivo.setActivo(false);
        when(ausencias.findById(12L)).thenReturn(Optional.of(pendiente(12L, 3L, "1.00")));
        when(catalogo.tipo(3L)).thenReturn(inactivo);
        when(ausencias.save(any())).thenAnswer(i -> i.getArgument(0));

        assertThat(service.resolver(12L, new RhRequests.Decision("RECHAZADA", null), "rh@empresa.mx").getEstado())
                .isEqualTo(EstadoAusencia.RECHAZADA);
    }

    @Test
    void rechazaResolucionesQueNoSonAprobarORechazar() {
        when(ausencias.findById(8L)).thenReturn(Optional.of(pendiente(8L, 2L, "1.00")));

        for (String estado : List.of("CANCELADA", "PENDIENTE", "OTRA")) {
            assertThatThrownBy(() -> service.resolver(8L, new RhRequests.Decision(estado, null), "rh@empresa.mx"))
                    .isInstanceOf(ValidationException.class).hasMessageContaining("Resolución inválida");
        }
    }

    @Test
    void laPersonaNoCancelaSolicitudesAjenasNiAprobadas() {
        RhAusencia ajena = pendiente(5L, 2L, "1.00");
        when(ausencias.findById(5L)).thenReturn(Optional.of(ajena));
        when(empleados.delUsuario("otro@empresa.mx")).thenReturn(EmpleadoModel.builder().id(99L).build());
        assertThatThrownBy(() -> service.cancelar(5L, "otro@empresa.mx", false))
                .isInstanceOf(ValidationException.class).hasMessageContaining("otro empleado");

        ajena.setEstado(EstadoAusencia.APROBADA);
        when(empleados.delUsuario("ana@empresa.mx")).thenReturn(empleado(true));
        assertThatThrownBy(() -> service.cancelar(5L, "ana@empresa.mx", false))
                .isInstanceOf(ValidationException.class).hasMessageContaining("ya no puede cancelarse");

        when(ausencias.save(any())).thenAnswer(i -> i.getArgument(0));
        assertThat(service.cancelar(5L, "rh@empresa.mx", true).getEstado()).isEqualTo(EstadoAusencia.CANCELADA);
    }
}
