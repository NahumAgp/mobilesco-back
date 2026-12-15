package com.mobilesco.mobilesco_back.modules.almacen.infrastructure.out.persistence.repositories;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.almacen.application.usecases.AlmacenService;
import com.mobilesco.mobilesco_back.modules.almacen.domain.models.AlmacenModel;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.NotFoundException;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.infrastructure.out.persistence.repositories.UnidadMedidaRepository;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AlmacenMapaIntegracionTest {

    @Autowired private AlmacenService service;
    @Autowired private AlmacenRepository almacenes;
    @Autowired private InsumoRepository insumos;
    @Autowired private UnidadMedidaRepository unidades;

    @Test
    void traeSoloInsumosActivosDelAlmacenConLoDisponible() {
        AlmacenModel generales = almacenes.findByNombreNormalizado("generales").orElseThrow();
        AlmacenModel herreria = almacenes.findByNombreNormalizado("herreria").orElseThrow();
        UnidadMedidaModel pieza = new UnidadMedidaModel();
        pieza.setNombre("Pieza mapa");
        pieza.setSimbolo("pzm");
        pieza.setEstado(true);
        pieza = unidades.save(pieza);
        guardar("MAPA-1", generales, pieza, true, false);
        guardar("MAPA-2", generales, pieza, false, false);
        guardar("MAPA-3", herreria, pieza, true, false);
        guardar("MAPA-4", generales, pieza, true, true);

        assertThat(service.insumosUbicados(generales.getId()))
                .filteredOn(i -> i.codigo().startsWith("MAPA-"))
                .singleElement()
                .satisfies(i -> {
                    assertThat(i.codigo()).isEqualTo("MAPA-1");
                    assertThat(i.ubicacion()).isEqualTo("C");
                    assertThat(i.fila()).isEqualTo("4");
                    assertThat(i.columna()).isEqualTo("3");
                    assertThat(i.disponible()).isEqualTo(6.0);
                    assertThat(i.unidad()).isEqualTo("pzm");
                });
    }

    @Test
    void avisaSiElAlmacenNoExiste() {
        assertThatThrownBy(() -> service.insumosUbicados(-1L)).isInstanceOf(NotFoundException.class);
    }

    private void guardar(String codigo, AlmacenModel almacen, UnidadMedidaModel unidad, boolean activo, boolean conjunto) {
        insumos.saveAndFlush(InsumoModel.builder().codigo(codigo).nombre(codigo).almacen(almacen).unidadMedida(unidad)
                .ubicacion("C").fila("4").columna("3").stockActual(10.0).stockApartado(4.0)
                .activo(activo).conjunto(conjunto).build());
    }
}
