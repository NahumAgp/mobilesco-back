package com.mobilesco.mobilesco_back.modules.almacen.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.almacen.domain.models.AlmacenModel;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.AlmacenRequestDTO;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.out.persistence.repositories.AlmacenRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;

class AlmacenServiceTest {

    private AlmacenRepository repository;
    private AlmacenService service;

    @BeforeEach
    void setUp() {
        repository = mock(AlmacenRepository.class);
        service = new AlmacenService(repository);
    }

    @Test
    void insumoSinAlmacenQuedaEnGenerales() {
        AlmacenModel generales = almacen(1L, "Generales", true);
        when(repository.findByNombreNormalizado("generales")).thenReturn(Optional.of(generales));

        assertThat(service.resolverParaInsumo(null)).isSameAs(generales);
    }

    @Test
    void noAsignaInsumosAUnAlmacenInactivo() {
        when(repository.findById(3L)).thenReturn(Optional.of(almacen(3L, "Herrería", false)));

        assertThatThrownBy(() -> service.resolverParaInsumo(3L))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("inactivo");
    }

    @Test
    void noDesactivaUnAlmacenConInsumosActivos() {
        when(repository.findById(3L)).thenReturn(Optional.of(almacen(3L, "Herrería", true)));
        when(repository.resumenInsumosPorAlmacen()).thenReturn(List.<Object[]>of(new Object[] {3L, 5L, 4L, 1L}));

        assertThatThrownBy(() -> service.actualizarEstado(3L, false))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("4 insumo(s) activo(s)");
        verify(repository, never()).save(any());
    }

    @Test
    void generalesNoSeDesactivaNiSeRenombra() {
        when(repository.findById(1L)).thenReturn(Optional.of(almacen(1L, "Generales", true)));
        when(repository.resumenInsumosPorAlmacen()).thenReturn(List.of());
        when(repository.findByNombreNormalizado(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.actualizarEstado(1L, false)).isInstanceOf(BadRequestException.class);

        AlmacenRequestDTO dto = new AlmacenRequestDTO();
        dto.setNombre("Pintura");
        assertThatThrownBy(() -> service.actualizar(1L, dto)).isInstanceOf(BadRequestException.class);
    }

    @Test
    void rechazaNombreDuplicadoSinImportarAcentos() {
        when(repository.findByNombreNormalizado("carpinteria"))
                .thenReturn(Optional.of(almacen(2L, "Carpintería", true)));
        AlmacenRequestDTO dto = new AlmacenRequestDTO();
        dto.setNombre("  CARPINTERIA ");

        assertThatThrownBy(() -> service.crear(dto))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Ya existe");
    }

    private static AlmacenModel almacen(Long id, String nombre, boolean activo) {
        AlmacenModel almacen = new AlmacenModel();
        almacen.setId(id);
        almacen.setNombre(nombre);
        almacen.setNombreNormalizado(AlmacenModel.normalizarNombre(nombre));
        almacen.setActivo(activo);
        return almacen;
    }
}
