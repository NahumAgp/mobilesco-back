package com.mobilesco.mobilesco_back.modules.producto.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.color.domain.models.ColorModel;
import com.mobilesco.mobilesco_back.modules.color.infrastructure.out.persistence.repositories.ColorRepository;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.out.persistence.repositories.CotizacionRepository;
import com.mobilesco.mobilesco_back.modules.costoindirecto.application.usecases.CostoIndirectoService;
import com.mobilesco.mobilesco_back.modules.costoindirecto.infrastructure.in.api.dtos.CifResumenDTO;
import com.mobilesco.mobilesco_back.modules.familia.domain.models.FamiliaModel;
import com.mobilesco.mobilesco_back.modules.imagen.application.usecases.ImagenService;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.linea.domain.models.LineaModel;
import com.mobilesco.mobilesco_back.modules.material.infrastructure.out.persistence.repositories.MaterialRepository;
import com.mobilesco.mobilesco_back.modules.modelo.domain.models.ModeloModel;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.out.persistence.repositories.ModeloRepository;
import com.mobilesco.mobilesco_back.modules.nivel.domain.models.NivelModel;
import com.mobilesco.mobilesco_back.modules.nivel.infrastructure.out.persistence.repositories.NivelRepository;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoInsumoModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.CatalogoFacetasDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ModeloCatalogoPublicoDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoInsumoRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoOperacionRepository;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.subfamilia.domain.models.SubfamiliaModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;

@ExtendWith(MockitoExtension.class)
class ProductoServiceCatalogoPublicoTest {

    @Mock ProductoRepository productoRepository;
    @Mock ModeloRepository modeloRepository;
    @Mock NivelRepository nivelRepository;
    @Mock ColorRepository colorRepository;
    @Mock MaterialRepository materialRepository;
    @Mock ProductoInsumoRepository productoInsumoRepository;
    @Mock ProductoOperacionRepository productoOperacionRepository;
    @Mock ImagenService imagenService;
    @Mock CostoIndirectoService costoIndirectoService;
    @Mock ProductoPlantillaModeloService productoPlantillaModeloService;
    @Mock CotizacionRepository cotizacionRepository;

    ProductoService service;

    FamiliaModel familiaRoperos;
    FamiliaModel familiaSalas;
    SubfamiliaModel subfamiliaTresPuertas;
    SubfamiliaModel subfamiliaDosPuertas;
    ColorModel negro;
    ColorModel blanco;
    NivelModel grande;
    NivelModel chico;
    ModeloModel ropero;
    ModeloModel roperoDos;
    ModeloModel sala;

    @BeforeEach
    void setUp() {
        service = new ProductoService(productoRepository, modeloRepository, nivelRepository,
                colorRepository, materialRepository, productoInsumoRepository,
                productoOperacionRepository, imagenService, costoIndirectoService,
                productoPlantillaModeloService, cotizacionRepository);

        familiaRoperos = familia(1L, "Roperos");
        familiaSalas = familia(2L, "Salas");
        subfamiliaTresPuertas = subfamilia(7L, "Roperos 3 puertas");
        subfamiliaDosPuertas = subfamilia(8L, "Roperos 2 puertas");
        negro = color(1L, "Negro", "#000000");
        blanco = color(2L, "Blanco", "#FFFFFF");
        grande = nivel(2L, "Grande");
        chico = nivel(3L, "Chico");

        ropero = modelo(10L, "Ropero Monarca", familiaRoperos, subfamiliaTresPuertas);
        roperoDos = modelo(11L, "Ropero Colonial", familiaRoperos, subfamiliaDosPuertas);
        sala = modelo(12L, "Sala Praga", familiaSalas, null);
    }

    @Test
    void usaElCostoCalculadoDelInsumoAunqueElRenglonConserveUnCostoInicial() {
        LocalDateTime fechaCompra = LocalDateTime.now().minusDays(3);
        UnidadMedidaModel unidad = new UnidadMedidaModel();
        unidad.setSimbolo("pza");
        InsumoModel insumo = InsumoModel.builder().id(259L).nombre("Concha infantil amarilla")
                .unidadMedida(unidad).costoCotizacion(120.0).fechaCostoCotizacion(fechaCompra).build();
        ProductoModel producto = ProductoModel.builder().id(34L).sku("ESC-01-P-AM")
                .nombre("Concha preescolar amarilla").build();
        ProductoInsumoModel renglon = ProductoInsumoModel.builder().producto(producto).insumo(insumo)
                .cantidad(1.0).desperdicioPorcentaje(0.0).costoUnitarioInicial(91.0)
                .fechaRegistro(LocalDateTime.now().minusDays(400)).build();
        when(productoRepository.findById(34L)).thenReturn(Optional.of(producto));
        when(productoInsumoRepository.findByProductoId(34L)).thenReturn(List.of(renglon));
        when(costoIndirectoService.obtenerResumen()).thenReturn(CifResumenDTO.builder()
                .configuracionId(1L).totalMensual(0.0).minutosProductivosMes(1.0).costoMinuto(0.0).build());

        var estructura = service.obtenerEstructuraCostos(34L);

        assertEquals(120.0, estructura.getInsumos().get(0).getCostoUnitario());
        assertEquals(fechaCompra, estructura.getInsumos().get(0).getFechaCostoCotizacion());
    }

    @Test
    void complementoFabricadoAportaManoDeObraYMinutosAlCif() {
        UnidadMedidaModel unidad = new UnidadMedidaModel();
        unidad.setSimbolo("pza");
        InsumoModel triplay = InsumoModel.builder().id(1L).nombre("Triplay").unidadMedida(unidad).costoCotizacion(320.0).build();
        InsumoModel asiento = InsumoModel.builder().id(2L).nombre("Asiento natural").conjunto(true).unidadMedida(unidad).build();
        asiento.getComponentes().add(com.mobilesco.mobilesco_back.modules.insumo.domain.models.ComponenteInsumoModel.builder()
                .conjunto(asiento).insumo(triplay).cantidad(0.0625).build());
        asiento.getOperacionesConjunto().add(com.mobilesco.mobilesco_back.modules.insumo.domain.models.OperacionConjuntoModel.builder()
                .conjunto(asiento).cantidad(1.0).tiempoMinutos(10.0)
                .operacion(com.mobilesco.mobilesco_back.modules.operacion.domain.models.OperacionModel.builder()
                        .id(5L).nombre("Lijado").costoMinuto(0.8).activo(true).build())
                .build());
        ProductoModel producto = ProductoModel.builder().id(35L).sku("SN01").nombre("Silla natural").build();
        ProductoInsumoModel renglon = ProductoInsumoModel.builder().producto(producto).insumo(asiento)
                .cantidad(2.0).desperdicioPorcentaje(0.0).build();
        when(productoRepository.findById(35L)).thenReturn(Optional.of(producto));
        when(productoInsumoRepository.findByProductoId(35L)).thenReturn(List.of(renglon));
        when(costoIndirectoService.obtenerResumen()).thenReturn(CifResumenDTO.builder()
                .configuracionId(1L).totalMensual(1000.0).minutosProductivosMes(1000.0).costoMinuto(1.0).build());

        var estructura = service.obtenerEstructuraCostos(35L);

        // Por asiento: materiales 20 + mano de obra 8 = 28; dos asientos = 56 y 20 minutos de CIF.
        var linea = estructura.getInsumos().get(0);
        assertEquals(28.0, linea.getCostoUnitario(), 1e-9);
        assertEquals(20.0, linea.getCostoMaterialesUnitario(), 1e-9);
        assertEquals(8.0, linea.getCostoManoObraUnitario(), 1e-9);
        assertEquals(16.0, estructura.getCostoManoObraComplementos(), 1e-9);
        assertEquals(20.0, estructura.getTiempoComplementosMinutos(), 1e-9);
        assertEquals(20.0, estructura.getCostoCif(), 1e-9);
        assertEquals(76.0, estructura.getCostoTotal(), 1e-9);
    }

    @Test
    void listaSinFiltrosDevuelveTodosLosModelosActivos() {
        when(modeloRepository.findByActivo(true)).thenReturn(List.of(ropero, roperoDos, sala));
        when(productoRepository.findByActivoTrue()).thenReturn(List.of(
                variante(100L, ropero, negro, chico),
                variante(101L, roperoDos, blanco, grande),
                variante(102L, sala, negro, grande)));

        List<ModeloCatalogoPublicoDTO> resultado = service.listarCatalogoPublico(null, null, null, null);

        assertEquals(3, resultado.size());
    }

    @Test
    void excluyeModelosDeLineasInactivas() {
        familiaSalas.getLinea().setActivo(false);
        when(modeloRepository.findByActivo(true)).thenReturn(List.of(ropero, sala));
        when(productoRepository.findByActivoTrue()).thenReturn(List.of(
                variante(100L, ropero, negro, chico),
                variante(102L, sala, negro, grande)));

        assertEquals(List.of(10L), service.listarCatalogoPublico(null, null, null, null)
                .stream().map(ModeloCatalogoPublicoDTO::getModeloId).toList());
    }

    @Test
    void fichaPublicaNoExponeModeloDeLineaInactiva() {
        familiaSalas.getLinea().setActivo(false);
        when(modeloRepository.findById(12L)).thenReturn(Optional.of(sala));

        assertThrows(ResourceNotFoundException.class, () -> service.obtenerFichaPublicaPorModelo(12L));
    }

    @Test
    void filtraPorFamiliaYSubfamilia() {
        when(modeloRepository.findByActivo(true)).thenReturn(List.of(ropero, roperoDos, sala));
        when(productoRepository.findByActivoTrue()).thenReturn(List.of(
                variante(100L, ropero, negro, chico),
                variante(101L, roperoDos, blanco, grande),
                variante(102L, sala, negro, grande)));

        List<ModeloCatalogoPublicoDTO> porFamilia = service.listarCatalogoPublico(1L, null, null, null);
        List<ModeloCatalogoPublicoDTO> porSubfamilia = service.listarCatalogoPublico(1L, 7L, null, null);

        assertEquals(2, porFamilia.size());
        assertEquals(1, porSubfamilia.size());
        assertEquals(10L, porSubfamilia.get(0).getModeloId());
    }

    @Test
    void filtroColorYTamanoExigeLaMismaVariante() {
        // ropero: variante negra-chica y blanca-grande; NO tiene negra-grande
        when(modeloRepository.findByActivo(true)).thenReturn(List.of(ropero));
        when(productoRepository.findByActivoTrue()).thenReturn(List.of(
                variante(100L, ropero, negro, chico),
                variante(101L, ropero, blanco, grande)));

        List<ModeloCatalogoPublicoDTO> negroChico = service.listarCatalogoPublico(null, null, 1L, 3L);
        List<ModeloCatalogoPublicoDTO> negroGrande = service.listarCatalogoPublico(null, null, 1L, 2L);

        assertEquals(1, negroChico.size());
        assertTrue(negroGrande.isEmpty());
    }

    @Test
    void modeloSinVariantesActivasNoEntraCuandoHayFiltroDeVariante() {
        when(modeloRepository.findByActivo(true)).thenReturn(List.of(ropero));
        when(productoRepository.findByActivoTrue()).thenReturn(List.of());

        assertTrue(service.listarCatalogoPublico(null, null, 1L, null).isEmpty());
        assertTrue(service.listarCatalogoPublico(null, null, null, null).isEmpty());
    }

    @Test
    void facetasCuentanModelosNoVariantes() {
        // ropero tiene DOS variantes negras: Negro debe contar 1 (un mueble), no 2
        when(modeloRepository.findByActivo(true)).thenReturn(List.of(ropero, roperoDos));
        when(productoRepository.findByActivoTrue()).thenReturn(List.of(
                variante(100L, ropero, negro, chico),
                variante(101L, ropero, negro, grande),
                variante(102L, roperoDos, blanco, grande)));

        CatalogoFacetasDTO facetas = service.obtenerFacetasPublicas(null, null);

        CatalogoFacetasDTO.ColorFacetaDTO facetaNegro = facetas.getColores().stream()
                .filter(c -> c.getId().equals(1L)).findFirst().orElseThrow();
        CatalogoFacetasDTO.TamanoFacetaDTO facetaGrande = facetas.getTamanos().stream()
                .filter(t -> t.getId().equals(2L)).findFirst().orElseThrow();

        assertEquals(1L, facetaNegro.getConteo());
        assertEquals("#000000", facetaNegro.getHex());
        assertEquals(2L, facetaGrande.getConteo());
    }

    @Test
    void facetasDeSubfamiliaRespetanSoloFamilia() {
        when(modeloRepository.findByActivo(true)).thenReturn(List.of(ropero, roperoDos, sala));
        when(productoRepository.findByActivoTrue()).thenReturn(List.of(
                variante(100L, ropero, negro, chico),
                variante(101L, roperoDos, blanco, grande)));

        // Con subfamilia 7 seleccionada, la faceta de subfamilias sigue listando las hermanas de la familia 1
        CatalogoFacetasDTO facetas = service.obtenerFacetasPublicas(1L, 7L);

        assertEquals(2, facetas.getSubfamilias().size());
        // pero colores/tamanos si se acotan a la subfamilia 7 (solo el ropero Monarca)
        assertEquals(1, facetas.getColores().size());
        assertEquals(1L, facetas.getColores().get(0).getId());
    }

    @Test
    void laWebSoloMuestraMueblesConFotoDelModeloODeUnaVariante() {
        ropero.setUrlImagen("/uploads/modelos/ropero.webp");
        when(modeloRepository.findByActivo(true)).thenReturn(List.of(ropero, roperoDos, sala));
        when(productoRepository.findByActivoTrue()).thenReturn(List.of(
                variante(100L, ropero, negro, chico),
                variante(101L, roperoDos, blanco, grande),
                variante(102L, sala, negro, grande)));
        when(imagenService.idsDeProductosConImagen()).thenReturn(Set.of(101L));

        List<Long> web = service.listarCatalogoPublico(null, null, null, null, true)
                .stream().map(ModeloCatalogoPublicoDTO::getModeloId).toList();
        List<Long> erp = service.listarCatalogoPublico(null, null, null, null, false)
                .stream().map(ModeloCatalogoPublicoDTO::getModeloId).toList();

        assertEquals(List.of(10L, 11L), web);
        assertEquals(List.of(10L, 11L, 12L), erp);
    }

    @Test
    void facetasDeLaWebNoCuentanMueblesSinFoto() {
        when(modeloRepository.findByActivo(true)).thenReturn(List.of(ropero, roperoDos));
        when(productoRepository.findByActivoTrue()).thenReturn(List.of(
                variante(100L, ropero, negro, chico),
                variante(101L, roperoDos, blanco, grande)));
        when(imagenService.idsDeProductosConImagen()).thenReturn(Set.of(100L));

        CatalogoFacetasDTO facetas = service.obtenerFacetasPublicas(null, null, true);

        assertEquals(List.of(1L), facetas.getColores().stream().map(CatalogoFacetasDTO.ColorFacetaDTO::getId).toList());
        assertEquals(List.of(7L), facetas.getSubfamilias().stream().map(CatalogoFacetasDTO.SubfamiliaFacetaDTO::getId).toList());
    }

    private FamiliaModel familia(Long id, String nombre) {
        FamiliaModel f = new FamiliaModel();
        f.setId(id);
        f.setNombre(nombre);
        f.setActivo(true);
        LineaModel linea = new LineaModel();
        linea.setId(id);
        linea.setActivo(true);
        f.setLinea(linea);
        return f;
    }

    private SubfamiliaModel subfamilia(Long id, String nombre) {
        SubfamiliaModel s = new SubfamiliaModel();
        s.setId(id);
        s.setNombre(nombre);
        return s;
    }

    private ColorModel color(Long id, String nombre, String hex) {
        ColorModel c = new ColorModel();
        c.setId(id);
        c.setNombre(nombre);
        c.setHex(hex);
        return c;
    }

    private NivelModel nivel(Long id, String nombre) {
        NivelModel n = new NivelModel();
        n.setId(id);
        n.setNombre(nombre);
        return n;
    }

    private ModeloModel modelo(Long id, String nombre, FamiliaModel familia, SubfamiliaModel subfamilia) {
        ModeloModel m = new ModeloModel();
        m.setId(id);
        m.setNombre(nombre);
        m.setActivo(true);
        m.setFamilia(familia);
        m.setSubfamilia(subfamilia);
        return m;
    }

    private ProductoModel variante(Long id, ModeloModel modelo, ColorModel color, NivelModel nivel) {
        return ProductoModel.builder()
                .id(id)
                .sku("SKU-" + id)
                .modelo(modelo)
                .color(color)
                .nivel(nivel)
                .activo(true)
                .build();
    }
}
