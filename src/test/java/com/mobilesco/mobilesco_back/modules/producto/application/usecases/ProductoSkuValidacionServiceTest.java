package com.mobilesco.mobilesco_back.modules.producto.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.color.domain.models.ColorModel;
import com.mobilesco.mobilesco_back.modules.familia.domain.models.FamiliaModel;
import com.mobilesco.mobilesco_back.modules.linea.domain.models.LineaModel;
import com.mobilesco.mobilesco_back.modules.material.domain.models.MaterialModel;
import com.mobilesco.mobilesco_back.modules.modelo.domain.models.ModeloModel;
import com.mobilesco.mobilesco_back.modules.nivel.domain.models.NivelModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ProductoSkuValidacionResponseDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;

@ExtendWith(MockitoExtension.class)
class ProductoSkuValidacionServiceTest {

    @Mock ProductoRepository productoRepository;

    private ProductoSkuValidacionService service;

    @BeforeEach
    void setUp() {
        service = new ProductoSkuValidacionService(productoRepository);
    }

    @Test
    void detectaSkuDescuadradoUsandoTodaLaClasificacionActual() {
        ProductoModel producto = producto(1L, "ANTERIOR");
        when(productoRepository.findAllByOrderByIdAsc()).thenReturn(List.of(producto));

        ProductoSkuValidacionResponseDTO respuesta = service.validar();

        assertEquals(1, respuesta.getInconsistentes());
        assertEquals(1, respuesta.getCorregibles());
        assertEquals("EPUM-01-P-AM", respuesta.getDetalles().get(0).getSkuEsperado());
        assertEquals("DESCUADRADO", respuesta.getDetalles().get(0).getEstado());
    }

    @Test
    void aceptaElSkuConLaLetraDeLaSubfamiliaAnteriorYLaConservaAlCorregir() {
        ProductoModel conLetra = producto(1L, "EPUMEM-01-P-AM");
        ProductoModel conLetraDescuadrado = producto(2L, "EPUMEM-01-P-ROJ");
        conLetraDescuadrado.getColor().setCodigo("AZ");
        when(productoRepository.findAllByOrderByIdAsc()).thenReturn(List.of(conLetra, conLetraDescuadrado));

        ProductoSkuValidacionResponseDTO respuesta = service.validar();

        assertEquals(1, respuesta.getCorrectos());
        assertEquals(1, respuesta.getCorregibles());
        assertEquals(2L, respuesta.getDetalles().get(0).getProductoId());
        assertEquals("EPUMEM-01-P-AZ", respuesta.getDetalles().get(0).getSkuEsperado());
    }

    @Test
    void elSkuDeUnProductoConComplementosLlevaCadaUnoEnElOrdenDeSuTipo() {
        var paleta = complemento(1L, 1, "GF", "NAT");
        var asiento = complemento(2L, 2, "AC", "NE");
        ProductoModel correcto = producto(1L, "EPUM-01-P-AM-GF-NAT-AC-NE");
        correcto.getComplementos().addAll(List.of(asiento, paleta));
        ProductoModel sinBloque = producto(2L, "EPUM-01-P-AM");
        sinBloque.getComplementos().add(paleta);
        when(productoRepository.findAllByOrderByIdAsc()).thenReturn(List.of(correcto, sinBloque));

        ProductoSkuValidacionResponseDTO respuesta = service.validar();

        assertEquals(1, respuesta.getCorrectos());
        assertEquals("EPUM-01-P-AM-GF-NAT", respuesta.getDetalles().get(0).getSkuEsperado());
    }

    private com.mobilesco.mobilesco_back.modules.complemento.domain.models.ProductoComplementoModel complemento(
            Long tipoId, int orden, String codigo, String colorCodigo) {
        var tipo = new com.mobilesco.mobilesco_back.modules.complemento.domain.models.ComplementoTipoModel();
        tipo.setId(tipoId);
        tipo.setOrden(orden);
        var modelo = new com.mobilesco.mobilesco_back.modules.complemento.domain.models.ComplementoModeloModel();
        modelo.setCodigo(codigo);
        modelo.setTipo(tipo);
        var color = new com.mobilesco.mobilesco_back.modules.color.domain.models.ColorModel();
        color.setCodigo(colorCodigo);
        var item = new com.mobilesco.mobilesco_back.modules.complemento.domain.models.ProductoComplementoModel();
        item.setTipo(tipo);
        item.setModelo(modelo);
        item.setColor(color);
        return item;
    }

    @Test
    void bloqueaClasificacionIncompletaSinInventarCodigo() {
        ProductoModel producto = producto(1L, "ANTERIOR");
        producto.setColor(null);
        when(productoRepository.findAllByOrderByIdAsc()).thenReturn(List.of(producto));

        ProductoSkuValidacionResponseDTO respuesta = service.validar();

        assertEquals(1, respuesta.getBloqueados());
        assertEquals("NO_VALIDABLE", respuesta.getDetalles().get(0).getEstado());
        assertTrue(respuesta.getDetalles().get(0).getMotivo().contains("color"));
    }

    @Test
    void detectaColisionEntreSkusCalculados() {
        ProductoModel primero = producto(1L, "SKU-1");
        ProductoModel segundo = producto(2L, "SKU-2");
        when(productoRepository.findAllByOrderByIdAsc()).thenReturn(List.of(primero, segundo));

        ProductoSkuValidacionResponseDTO respuesta = service.validar();

        assertEquals(2, respuesta.getBloqueados());
        assertTrue(respuesta.getDetalles().stream().allMatch(item -> "CONFLICTO".equals(item.getEstado())));
    }

    @Test
    void corrigeEnDosFasesParaEvitarChoquesConLaRestriccionUnica() {
        ProductoModel producto = producto(1L, "ANTERIOR");
        when(productoRepository.findAllForSkuUpdate()).thenReturn(List.of(producto));

        ProductoSkuValidacionResponseDTO respuesta = service.corregir();

        assertEquals("EPUM-01-P-AM", producto.getSku());
        assertEquals(1, respuesta.getActualizados());
        assertEquals(1, respuesta.getCorrectos());
        verify(productoRepository, times(2)).saveAllAndFlush(anyList());
    }

    private ProductoModel producto(Long id, String sku) {
        LineaModel linea = new LineaModel();
        linea.setId(1L);
        linea.setCodigo("E");

        FamiliaModel familia = new FamiliaModel();
        familia.setId(2L);
        familia.setCodigo("PU");
        familia.setLinea(linea);

        ModeloModel modelo = new ModeloModel();
        modelo.setId(4L);
        modelo.setCodigo("M");
        modelo.setFamilia(familia);
        modelo.setSkuSubfamiliaAnterior("ME");

        NivelModel nivel = new NivelModel();
        nivel.setId(5L);
        nivel.setCodigo("01");
        nivel.setModelo(modelo);

        MaterialModel material = new MaterialModel();
        material.setId(6L);
        material.setCodigo("P");

        ColorModel color = new ColorModel();
        color.setId(7L);
        color.setCodigo("AM");

        return ProductoModel.builder()
                .id(id)
                .sku(sku)
                .nombre("Producto " + id)
                .modelo(modelo)
                .nivel(nivel)
                .material(material)
                .color(color)
                .build();
    }
}
