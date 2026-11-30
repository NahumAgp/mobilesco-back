package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.empleado.application.usecases.EmpleadoConsultaService;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.OrigenAsistencia;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhAsistencia;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhAsistenciaRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@ExtendWith(MockitoExtension.class)
class AsistenciaServiceTest {
    @Mock EmpleadoConsultaService empleados;
    @Mock RhAsistenciaRepository asistencias;
    @InjectMocks AsistenciaService service;

    private static final EmpleadoModel ANA = EmpleadoModel.builder().id(1L).nombre("Ana").activo(true).build();

    @Test
    void rechazaEntradaDuplicadaYCierraLaAbierta() {
        when(empleados.delUsuario("ana@empresa.mx")).thenReturn(ANA);
        when(empleados.bloquear(1L)).thenReturn(ANA);
        AtomicReference<RhAsistencia> abierta = new AtomicReference<>();
        when(asistencias.findFirstByEmpleadoIdAndSalidaIsNullOrderByEntradaDesc(1L))
                .thenAnswer(i -> Optional.ofNullable(abierta.get()));
        when(asistencias.save(any())).thenAnswer(i -> { RhAsistencia a = i.getArgument(0); abierta.set(a); return a; });

        RhAsistencia entrada = service.marcarEntrada("ana@empresa.mx");
        assertThat(entrada.getOrigen()).isEqualTo(OrigenAsistencia.USUARIO);
        assertThatThrownBy(() -> service.marcarEntrada("ana@empresa.mx"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("entrada sin salida");

        service.marcarSalida("ana@empresa.mx");
        assertThat(abierta.get().getSalida()).isAfter(abierta.get().getEntrada());
        verify(asistencias, times(2)).save(any());
    }

    @Test
    void salidaSinEntradaAbiertaFalla() {
        when(empleados.delUsuario("ana@empresa.mx")).thenReturn(ANA);
        when(asistencias.findFirstByEmpleadoIdAndSalidaIsNullOrderByEntradaDesc(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.marcarSalida("ana@empresa.mx"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("No hay una entrada abierta");
    }

    @Test
    void correccionExigeJustificacionYSinTraslape() {
        RhAsistencia registro = new RhAsistencia();
        registro.setId(7L); registro.setEmpleadoId(1L);
        when(asistencias.findById(7L)).thenReturn(Optional.of(registro));
        LocalDateTime entrada = LocalDateTime.of(2026, 11, 20, 8, 0);
        LocalDateTime salida = entrada.plusHours(9);

        assertThatThrownBy(() -> service.corregir(7L, entrada, salida, "  ", "rh@empresa.mx"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("justificación");
        assertThatThrownBy(() -> service.corregir(7L, salida, entrada, "Olvidó checar", "rh@empresa.mx"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("inválidas");

        when(asistencias.existeTraslape(1L, 7L, entrada, salida)).thenReturn(true);
        assertThatThrownBy(() -> service.corregir(7L, entrada, salida, "Olvidó checar", "rh@empresa.mx"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("superpone");

        when(asistencias.existeTraslape(1L, 7L, entrada, salida)).thenReturn(false);
        when(asistencias.save(any())).thenAnswer(i -> i.getArgument(0));
        RhAsistencia corregida = service.corregir(7L, entrada, salida, " Olvidó checar ", "rh@empresa.mx");
        assertThat(corregida.getOrigen()).isEqualTo(OrigenAsistencia.CORRECCION);
        assertThat(corregida.getNota()).isEqualTo("Olvidó checar");
    }
}
