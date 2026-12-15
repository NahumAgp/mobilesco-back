package com.mobilesco.mobilesco_back.modules.modelo.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.familia.domain.models.FamiliaModel;
import com.mobilesco.mobilesco_back.modules.imagen.infrastructure.out.persistence.repositories.ImagenRepository;
import com.mobilesco.mobilesco_back.modules.modelo.domain.models.ModeloModel;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.out.persistence.repositories.ModeloRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;

@ExtendWith(MockitoExtension.class)
class ModeloBuscadorServiceTest {
    @Mock ModeloRepository modelos;
    @Mock ProductoRepository productos;
    @Mock ImagenRepository imagenes;
    @InjectMocks ModeloBuscadorService service;

    private ModeloModel modelo(long id, String nombre, String urlImagen) {
        ModeloModel modelo = new ModeloModel();
        modelo.setId(id);
        modelo.setNombre(nombre);
        modelo.setUrlImagen(urlImagen);
        FamiliaModel familia = new FamiliaModel();
        familia.setNombre("SILLAS");
        modelo.setFamilia(familia);
        return modelo;
    }

    @Test
    void juntaLosSkuDeCadaModeloYUsaLaFotoDeUnProductoSiElModeloNoTiene() {
        when(modelos.findByActivo(true)).thenReturn(List.of(
                modelo(2L, "Silla Arpa", null), modelo(1L, "Banco", "/uploads/modelos/1/banco.jpg"), modelo(3L, "Mesa", null)));
        when(productos.findSkusActivosPorModelo()).thenReturn(List.of(
                new Object[] { 2L, 20L, "SARP01" }, new Object[] { 2L, 21L, "SARP02" }, new Object[] { 1L, 10L, "BAN01" }));
        when(imagenes.findUrlsPorProducto()).thenReturn(List.of(
                new Object[] { 21L, "/uploads/productos/21/rojo.jpg" }, new Object[] { 21L, "/uploads/productos/21/otra.jpg" },
                new Object[] { 10L, "/uploads/productos/10/banco.jpg" }));

        var lista = service.listar();

        assertThat(lista).extracting(m -> m.nombre()).containsExactly("Banco", "Mesa", "Silla Arpa");
        assertThat(lista.get(0).urlImagen()).isEqualTo("/uploads/modelos/1/banco.jpg");
        assertThat(lista.get(1).skus()).isEmpty();
        assertThat(lista.get(1).urlImagen()).isNull();
        assertThat(lista.get(2).skus()).containsExactly("SARP01", "SARP02");
        assertThat(lista.get(2).urlImagen()).isEqualTo("/uploads/productos/21/rojo.jpg");
        assertThat(lista.get(2).familiaNombre()).isEqualTo("SILLAS");
    }
}
