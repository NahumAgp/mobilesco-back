package com.mobilesco.mobilesco_back.modules.modelo.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.centrotrabajo.domain.models.CentroTrabajoModel;
import com.mobilesco.mobilesco_back.modules.familia.domain.models.FamiliaModel;
import com.mobilesco.mobilesco_back.modules.linea.domain.models.LineaModel;
import com.mobilesco.mobilesco_back.modules.material.domain.models.MaterialModel;
import com.mobilesco.mobilesco_back.modules.modelo.domain.models.ModeloModel;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloCategoriaDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloOperacionDTO;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.in.api.dtos.ModeloUpdateDTO;
import com.mobilesco.mobilesco_back.modules.nivel.domain.models.NivelModel;
import com.mobilesco.mobilesco_back.modules.operacion.domain.models.OperacionModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoOperacionModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoOperacionRepository;

import jakarta.persistence.EntityManager;

/** Guardar un modelo cuya plantilla repite una operación en varios materiales. */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class ModeloOperacionesPorMaterialIntegracionTest {

    @Autowired ModeloService modeloService;
    @Autowired ProductoOperacionRepository productoOperacionRepository;
    @Autowired EntityManager em;

    private MaterialModel polipropileno;
    private MaterialModel triplay;
    private MaterialModel formaica;
    private OperacionModel corte;
    private OperacionModel carpinteria;
    private ModeloModel modelo;
    private NivelModel nivel;

    @BeforeEach
    void datos() {
        String clave = UUID.randomUUID().toString().substring(0, 6);
        LineaModel linea = new LineaModel();
        linea.setCodigo("L" + clave);
        linea.setNombre("Linea " + clave);
        em.persist(linea);
        FamiliaModel familia = new FamiliaModel();
        familia.setCodigo("F" + clave);
        familia.setNombre("Familia " + clave);
        familia.setLinea(linea);
        em.persist(familia);
        polipropileno = material("P" + clave);
        triplay = material("T" + clave);
        formaica = material("F" + clave);
        CentroTrabajoModel centro = new CentroTrabajoModel();
        centro.setCodigo("C" + clave);
        centro.setNombre("Centro " + clave);
        centro.setCostoHora(60.0);
        em.persist(centro);
        corte = operacion("CORTE-" + clave, centro);
        carpinteria = operacion("CARP-" + clave, centro);

        modelo = new ModeloModel();
        modelo.setCodigo("M" + clave);
        modelo.setNombre("CONCHA CON PALETA " + clave);
        modelo.setFamilia(familia);
        modelo.getMateriales().addAll(Set.of(polipropileno, triplay, formaica));
        em.persist(modelo);
        nivel = new NivelModel();
        nivel.setCodigo("01");
        nivel.setNombre("PRIMARIA");
        nivel.setModelo(modelo);
        em.persist(nivel);
        em.flush();
    }

    @Test
    void alQuitarMaterialesGuardaAunqueLleguenSusOperaciones() {
        ProductoModel silla = producto("SILLA-P", polipropileno);

        guardar(List.of(polipropileno.getId()), List.of(
                plantilla(corte, polipropileno, 16),
                plantilla(carpinteria, triplay, 1),
                plantilla(carpinteria, formaica, 1)));

        assertThat(operaciones(silla))
                .extracting(item -> item.getOperacion().getId(), ProductoOperacionModel::getCantidad)
                .containsExactly(tuple(corte.getId(), 16));
    }

    @Test
    void cadaProductoHeredaSoloLasOperacionesDeSuMaterial() {
        ProductoModel sillaPolipropileno = producto("SILLA-P", polipropileno);
        ProductoModel sillaFormaica = producto("SILLA-F", formaica);

        guardar(List.of(polipropileno.getId(), triplay.getId(), formaica.getId()), List.of(
                plantilla(corte, polipropileno, 16),
                plantilla(corte, formaica, 4),
                plantilla(carpinteria, triplay, 2),
                plantilla(carpinteria, formaica, 3)));

        assertThat(operaciones(sillaPolipropileno))
                .extracting(item -> item.getOperacion().getId(), ProductoOperacionModel::getCantidad)
                .containsExactly(tuple(corte.getId(), 16));
        assertThat(operaciones(sillaFormaica))
                .extracting(item -> item.getOperacion().getId(), ProductoOperacionModel::getCantidad)
                .containsExactlyInAnyOrder(tuple(corte.getId(), 4), tuple(carpinteria.getId(), 3));
    }

    private void guardar(List<Long> materiales, List<ModeloOperacionDTO> operaciones) {
        ModeloCategoriaDTO categoria = new ModeloCategoriaDTO();
        categoria.setId(nivel.getId());
        categoria.setCodigo("01");
        categoria.setNombre("PRIMARIA");
        categoria.setInsumos(List.of());
        categoria.setOperaciones(operaciones);
        ModeloUpdateDTO dto = new ModeloUpdateDTO();
        dto.setMateriales(materiales);
        dto.setCategorias(List.of(categoria));
        modeloService.actualizar(modelo.getId(), dto);
        em.flush();
        em.clear();
    }

    private List<ProductoOperacionModel> operaciones(ProductoModel producto) {
        return productoOperacionRepository.findByProductoIdOrderByOrdenAsc(producto.getId());
    }

    private ModeloOperacionDTO plantilla(OperacionModel operacion, MaterialModel material, int cantidad) {
        return ModeloOperacionDTO.builder().id(operacion.getId()).materialId(material.getId()).cantidad(cantidad).build();
    }

    private ProductoModel producto(String sku, MaterialModel material) {
        ProductoModel producto = ProductoModel.builder().sku(sku + "-" + UUID.randomUUID().toString().substring(0, 6))
                .nombre(sku).activo(true).modelo(modelo).nivel(nivel).material(material).build();
        em.persist(producto);
        em.flush();
        return producto;
    }

    private MaterialModel material(String codigo) {
        MaterialModel material = MaterialModel.builder().codigo(codigo).nombre("Material " + codigo).build();
        em.persist(material);
        return material;
    }

    private OperacionModel operacion(String codigo, CentroTrabajoModel centro) {
        OperacionModel operacion = OperacionModel.builder().codigo(codigo).nombre(codigo).tiempoOperacion(2.0)
                .costoMinuto(1.0).centroTrabajo(centro).build();
        em.persist(operacion);
        return operacion;
    }
}
