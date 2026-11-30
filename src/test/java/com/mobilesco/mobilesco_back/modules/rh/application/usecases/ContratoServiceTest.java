package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.empleado.application.usecases.EmpleadoConsultaService;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoContrato;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhContrato;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhContratoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@ExtendWith(MockitoExtension.class)
class ContratoServiceTest {
    @Mock EmpleadoConsultaService empleados;
    @Mock RhContratoRepository contratos;
    @InjectMocks ContratoService service;

    private static RhContrato contrato(EstadoContrato estado, LocalDate inicio, LocalDate fin) {
        RhContrato c = new RhContrato();
        c.setId(10L); c.setEmpleadoId(1L); c.setEstado(estado); c.setFechaInicio(inicio); c.setFechaFin(fin);
        return c;
    }

    @Test
    void activacionBloqueaPeriodosSuperpuestosYUsaFinIndefinido() {
        when(contratos.findById(10L)).thenReturn(Optional.of(contrato(EstadoContrato.BORRADOR, LocalDate.of(2026, 6, 1), null)));
        when(contratos.existeTraslape(eq(1L), any(), eq(LocalDate.of(2026, 6, 1)), eq(ContratoService.SIN_FIN))).thenReturn(true);

        assertThatThrownBy(() -> service.activar(10L))
                .isInstanceOf(ValidationException.class).hasMessageContaining("contrato en ese periodo");
        verify(empleados).bloquear(1L);
        verify(contratos, never()).save(any());
    }

    @Test
    void activaBorradorSinTraslape() {
        when(contratos.findById(10L)).thenReturn(Optional.of(contrato(EstadoContrato.BORRADOR, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))));
        when(contratos.existeTraslape(anyLong(), any(), any(), any())).thenReturn(false);
        when(contratos.save(any())).thenAnswer(i -> i.getArgument(0));

        assertThat(service.activar(10L).getEstado()).isEqualTo(EstadoContrato.ACTIVO);
    }

    @Test
    void soloSeEditaElBorradorYNoCambiaDePersona() {
        var dto = new RhRequests.Contrato(1L, "INDEFINIDO", LocalDate.of(2026, 1, 1), null, new BigDecimal("9000"), "SEMANAL", null);
        when(contratos.findById(10L)).thenReturn(Optional.of(contrato(EstadoContrato.ACTIVO, LocalDate.of(2026, 1, 1), null)));
        assertThatThrownBy(() -> service.actualizar(10L, dto))
                .isInstanceOf(ValidationException.class).hasMessageContaining("borrador");

        when(contratos.findById(10L)).thenReturn(Optional.of(contrato(EstadoContrato.BORRADOR, LocalDate.of(2026, 1, 1), null)));
        var otraPersona = new RhRequests.Contrato(2L, "INDEFINIDO", LocalDate.of(2026, 1, 1), null, null, null, null);
        assertThatThrownBy(() -> service.actualizar(10L, otraPersona))
                .isInstanceOf(ValidationException.class).hasMessageContaining("reasignar");
    }

    @Test
    void finalizarExigeContratoActivoYFechaValida() {
        when(contratos.findById(10L)).thenReturn(Optional.of(contrato(EstadoContrato.ACTIVO, LocalDate.of(2026, 3, 1), null)));
        assertThatThrownBy(() -> service.finalizar(10L, LocalDate.of(2026, 2, 1)))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Fecha fin inválida");

        when(contratos.save(any())).thenAnswer(i -> i.getArgument(0));
        RhContrato finalizado = service.finalizar(10L, LocalDate.of(2026, 11, 30));
        assertThat(finalizado.getEstado()).isEqualTo(EstadoContrato.FINALIZADO);
        assertThat(finalizado.getFechaFin()).isEqualTo(LocalDate.of(2026, 11, 30));
    }
}
