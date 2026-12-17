package com.mobilesco.mobilesco_back.modules.modelo.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.familia.domain.models.FamiliaModel;
import com.mobilesco.mobilesco_back.modules.linea.domain.models.LineaModel;
import com.mobilesco.mobilesco_back.modules.modelo.domain.models.ModeloModel;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloEliminacionDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloResponseDTO;
import com.mobilesco.mobilesco_back.modules.nivel.domain.models.NivelModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;

import jakarta.persistence.EntityManager;

/** Eliminar un modelo con sus productos, o quitarlo de la lista si ya tiene movimientos. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ModeloEliminacionServiceIntegracionTest {

    @Autowired ModeloEliminacionService eliminacionService;
    @Autowired ModeloService modeloService;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager em;

    private String clave;
    private FamiliaModel familia;
    private ModeloModel modelo;
    private NivelModel nivel;

    @BeforeEach
    void datos() {
        clave = UUID.randomUUID().toString().substring(0, 6);
        LineaModel linea = new LineaModel();
        linea.setCodigo("L" + clave);
        linea.setNombre("Linea " + clave);
        em.persist(linea);
        familia = new FamiliaModel();
        familia.setCodigo("F" + clave);
        familia.setNombre("Familia " + clave);
        familia.setLinea(linea);
        em.persist(familia);
        modelo = new ModeloModel();
        modelo.setCodigo("M" + clave);
        modelo.setNombre("SILLA " + clave);
        modelo.setFamilia(familia);
        em.persist(modelo);
        nivel = new NivelModel();
        nivel.setCodigo("01");
        nivel.setNombre("PRIMARIA");
        nivel.setModelo(modelo);
        em.persist(nivel);
        em.flush();
    }

    @Test
    void eliminaElModeloAunqueTengaProductos() {
        ProductoModel uno = producto("A");
        producto("B");
        jdbc.update("""
                INSERT INTO costo_fuente_hoja (archivo, archivo_sha256, hoja, celdas_json, producto_id, estado)
                VALUES ('costos.xlsx', ?, 'SILLA', '{}', ?, 'OK')""", "a".repeat(58) + clave, uno.getId());

        ModeloEliminacionDTO revision = eliminacionService.revisar(modelo.getId());
        assertThat(revision.productos()).isEqualTo(2);
        assertThat(revision.puedeEliminar()).isTrue();

        eliminacionService.eliminar(modelo.getId());
        em.clear();

        assertThat(em.find(ModeloModel.class, modelo.getId())).isNull();
        assertThat(em.find(ProductoModel.class, uno.getId())).isNull();
        assertThat(em.find(NivelModel.class, nivel.getId())).isNull();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM costo_fuente_hoja WHERE hoja = 'SILLA' AND producto_id IS NULL"
                + " AND archivo_sha256 LIKE ?", Long.class, "%" + clave)).isEqualTo(1);
    }

    @Test
    void conProductoTerminadoNoSeEliminaPeroSeQuitaDeLaLista() {
        ProductoModel silla = producto("A");
        jdbc.update("""
                INSERT INTO inventario_producto_terminado (producto_id, color, existencia, reservado, fecha_actualizacion)
                VALUES (?, 'NEGRO', 3, 0, CURRENT_TIMESTAMP)""", silla.getId());

        ModeloEliminacionDTO revision = eliminacionService.revisar(modelo.getId());
        assertThat(revision.puedeEliminar()).isFalse();
        assertThat(revision.inventarioTerminado()).isEqualTo(1);
        assertThatThrownBy(() -> eliminacionService.eliminar(modelo.getId()))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("1 registro de producto terminado");

        eliminacionService.quitarDeLista(modelo.getId());
        em.flush();
        em.clear();

        ModeloModel guardado = em.find(ModeloModel.class, modelo.getId());
        assertThat(guardado.getEliminado()).isTrue();
        assertThat(guardado.getActivo()).isFalse();
        assertThat(em.find(ProductoModel.class, silla.getId()).getActivo()).isFalse();
        assertThat(modeloService.obtenerPaginado(0, null, null, null, clave, null, null).getContent())
                .extracting(ModeloResponseDTO::getId)
                .doesNotContain(modelo.getId());
        assertThat(modeloService.obtenerPorFamilia(familia.getId())).isEmpty();
    }

    @Test
    void describeLosMovimientosQueLoImpiden() {
        ModeloEliminacionDTO revision = new ModeloEliminacionDTO(1L, 4, 2, 1, 0, 3, false);
        assertThat(ModeloEliminacionService.describirMovimientos(revision))
                .isEqualTo("2 pedidos de venta, 1 cotización y 3 registros de producto terminado");
    }

    private ProductoModel producto(String sufijo) {
        ProductoModel producto = ProductoModel.builder().sku("S" + clave + sufijo).nombre("SILLA " + sufijo)
                .activo(true).modelo(modelo).nivel(nivel).build();
        em.persist(producto);
        em.flush();
        return producto;
    }
}
