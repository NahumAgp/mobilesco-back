package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.areatrabajo.infrastructure.out.persistence.repositories.AreaTrabajoRepository;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoVacante;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EtapaCandidatura;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhCandidatura;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhVacante;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhCandidaturaRepository;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhVacanteRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@ExtendWith(MockitoExtension.class)
class ReclutamientoServiceTest {
    @Mock AreaTrabajoRepository areas;
    @Mock RhVacanteRepository vacantes;
    @Mock RhCandidaturaRepository candidaturas;
    @InjectMocks ReclutamientoService service;

    private RhCandidatura candidatura(EtapaCandidatura etapa, EstadoVacante estadoVacante) {
        RhVacante v = new RhVacante();
        v.setId(3L); v.setEstado(estadoVacante);
        RhCandidatura c = new RhCandidatura();
        c.setId(4L); c.setVacanteId(3L); c.setEtapa(etapa);
        when(vacantes.findById(3L)).thenReturn(Optional.of(v));
        when(candidaturas.findById(4L)).thenReturn(Optional.of(c));
        return c;
    }

    @Test
    void mueveCandidaturaSinDistinguirMayusculas() {
        candidatura(EtapaCandidatura.NUEVA, EstadoVacante.ABIERTA);
        when(candidaturas.save(any())).thenAnswer(i -> i.getArgument(0));

        assertThat(service.moverCandidatura(4L, "entrevista").getEtapa()).isEqualTo(EtapaCandidatura.ENTREVISTA);
    }

    @Test
    void rechazaEtapasInvalidasYRegresarANueva() {
        candidatura(EtapaCandidatura.REVISION, EstadoVacante.ABIERTA);

        assertThatThrownBy(() -> service.moverCandidatura(4L, "PROMOVIDA")).isInstanceOf(ValidationException.class).hasMessage("Etapa inválida");
        assertThatThrownBy(() -> service.moverCandidatura(4L, "NUEVA")).isInstanceOf(ValidationException.class).hasMessage("Etapa inválida");
    }

    @Test
    void etapasFinalesYVacantesCerradasNoAdmitenCambios() {
        candidatura(EtapaCandidatura.CONTRATADA, EstadoVacante.ABIERTA);
        assertThatThrownBy(() -> service.moverCandidatura(4L, "OFERTA")).hasMessageContaining("ya no admite cambios");

        candidatura(EtapaCandidatura.OFERTA, EstadoVacante.CERRADA);
        assertThatThrownBy(() -> service.moverCandidatura(4L, "CONTRATADA")).hasMessageContaining("ya no admite cambios");
        verify(candidaturas, never()).save(any());
    }
}
