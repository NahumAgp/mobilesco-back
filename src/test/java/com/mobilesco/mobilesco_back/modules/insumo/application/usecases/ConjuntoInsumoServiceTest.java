package com.mobilesco.mobilesco_back.modules.insumo.application.usecases;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.*;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.ConjuntoInsumoDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.infrastructure.out.persistence.repositories.UnidadMedidaRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.operacion.domain.models.OperacionModel;
import com.mobilesco.mobilesco_back.modules.operacion.infrastructure.out.persistence.repositories.OperacionRepository;

class ConjuntoInsumoServiceTest {
    private final InsumoRepository insumos = mock(InsumoRepository.class);
    private final UnidadMedidaRepository unidades = mock(UnidadMedidaRepository.class);
    private final OperacionRepository operaciones = mock(OperacionRepository.class);
    private final ConjuntoInsumoService servicio = new ConjuntoInsumoService(insumos, unidades, operaciones);

    private void preparar() {
        var unidad = new UnidadMedidaModel(); unidad.setId(1L); unidad.setEstado(true); unidad.setSimbolo("pz");
        when(unidades.findById(1L)).thenReturn(Optional.of(unidad));
        when(insumos.findById(2L)).thenReturn(Optional.of(InsumoModel.builder().id(2L).nombre("Tubo").unidadMedida(unidad).costoCotizacion(5.0).build()));
        when(insumos.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
    }
    private ConjuntoInsumoDTO dto(Long version, double cantidad) {
        return new ConjuntoInsumoDTO(null, "Travesanos", "", 1L, null, null, version,
                List.of(new ConjuntoInsumoDTO.Componente(2L, null, null, cantidad, null)));
    }
    @Test void creaDespieceReferenciadoYCalculaCosto() {
        preparar();
        var creado = servicio.guardar(null, dto(null, 2));
        assertEquals(10.0, creado.costoCotizacion());
        assertEquals(2L, creado.componentes().getFirst().insumoId());
    }
    @Test void rechazaCantidadesNoFinitas() {
        preparar();
        assertThrows(ValidationException.class, () -> servicio.guardar(null, dto(null, Double.POSITIVE_INFINITY)));
        verify(insumos, never()).saveAndFlush(any());
    }
    @Test void rechazaEdicionObsoleta() {
        when(insumos.findByIdForUpdate(3L)).thenReturn(Optional.of(InsumoModel.builder().conjunto(true).version(2L).build()));
        assertThrows(ValidationException.class, () -> servicio.guardar(3L, dto(1L, 2)));
        verify(insumos, never()).saveAndFlush(any());
    }
    @Test void noPermiteConjuntosAnidados() {
        preparar();
        when(insumos.findById(2L)).thenReturn(Optional.of(InsumoModel.builder().id(2L).conjunto(true).build()));
        assertThrows(ValidationException.class, () -> servicio.guardar(null, dto(null, 2)));
    }

    private ConjuntoInsumoDTO complemento(List<ConjuntoInsumoDTO.Componente> componentes, List<ConjuntoInsumoDTO.Operacion> ops) {
        return new ConjuntoInsumoDTO(null, "Asiento preescolar natural", "", 1L, null, null, null,
                componentes, ops, null, null, null);
    }
    private void prepararOperacion() {
        when(operaciones.findById(9L)).thenReturn(Optional.of(OperacionModel.builder().id(9L).nombre("Lijado")
                .tiempoOperacion(2.0).costoMinuto(0.5).activo(true).build()));
    }

    @Test void calculaCantidadConRendimientoYMerma() {
        preparar();
        // 2 capas de hoja / 32 asientos por hoja con 10% de merma = 0.06875 hoja por asiento
        var creado = servicio.guardar(null, complemento(List.of(
                new ConjuntoInsumoDTO.Componente(2L, null, null, null, null, 2.0, 32.0, 10.0)), List.of()));
        var c = creado.componentes().getFirst();
        assertEquals(0.06875, c.cantidad(), 1e-9);
        assertEquals(2.0, c.consumo());
        assertEquals(32.0, c.rendimiento());
        assertEquals(0.34375, creado.costoCotizacion(), 1e-9);
    }

    @Test void sumaManoDeObraAlCostoDelComplemento() {
        preparar();
        prepararOperacion();
        // 3 veces x 2 min estandar x 0.5 $/min = 3.00; 1 hoja x 5.00 = 5.00
        var creado = servicio.guardar(null, complemento(List.of(new ConjuntoInsumoDTO.Componente(2L, null, null, 1.0, null)),
                List.of(new ConjuntoInsumoDTO.Operacion(9L, null, null, null, 3.0, null, null, null, null, null))));
        assertEquals(5.0, creado.costoMateriales(), 1e-9);
        assertEquals(3.0, creado.costoManoObra(), 1e-9);
        assertEquals(6.0, creado.minutosManoObra(), 1e-9);
        assertEquals(8.0, creado.costoCotizacion(), 1e-9);
        assertEquals(3.0, creado.operaciones().getFirst().importe(), 1e-9);
    }

    @Test void respetaMinutosCapturadosPorComplemento() {
        preparar();
        prepararOperacion();
        var creado = servicio.guardar(null, complemento(List.of(new ConjuntoInsumoDTO.Componente(2L, null, null, 1.0, null)),
                List.of(new ConjuntoInsumoDTO.Operacion(9L, null, null, null, 1.0, 4.0, null, null, null, null))));
        assertEquals(2.0, creado.costoManoObra(), 1e-9);
    }

    @Test void rechazaOperacionRepetidaOInactiva() {
        preparar();
        prepararOperacion();
        var op = new ConjuntoInsumoDTO.Operacion(9L, null, null, null, 1.0, null, null, null, null, null);
        var base = List.of(new ConjuntoInsumoDTO.Componente(2L, null, null, 1.0, null));
        assertThrows(ValidationException.class, () -> servicio.guardar(null, complemento(base, List.of(op, op))));
        when(operaciones.findById(9L)).thenReturn(Optional.of(OperacionModel.builder().id(9L).nombre("Lijado").activo(false).build()));
        assertThrows(ValidationException.class, () -> servicio.guardar(null, complemento(base, List.of(op))));
        verify(insumos, never()).saveAndFlush(any());
    }

    @Test void rechazaMermaORendimientoInvalidos() {
        preparar();
        assertThrows(ValidationException.class, () -> servicio.guardar(null, complemento(List.of(
                new ConjuntoInsumoDTO.Componente(2L, null, null, null, null, 2.0, 0.0, null)), List.of())));
        assertThrows(ValidationException.class, () -> servicio.guardar(null, complemento(List.of(
                new ConjuntoInsumoDTO.Componente(2L, null, null, null, null, 2.0, 32.0, 100.0)), List.of())));
        verify(insumos, never()).saveAndFlush(any());
    }

    @Test void costoPendienteSiUnMaterialNoTieneCosto() {
        var unidad = new UnidadMedidaModel(); unidad.setId(1L); unidad.setEstado(true); unidad.setSimbolo("pz");
        when(unidades.findById(1L)).thenReturn(Optional.of(unidad));
        when(insumos.findById(2L)).thenReturn(Optional.of(InsumoModel.builder().id(2L).nombre("Triplay").unidadMedida(unidad).build()));
        when(insumos.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        prepararOperacion();
        var creado = servicio.guardar(null, complemento(List.of(new ConjuntoInsumoDTO.Componente(2L, null, null, 1.0, null)),
                List.of(new ConjuntoInsumoDTO.Operacion(9L, null, null, null, 1.0, null, null, null, null, null))));
        assertNull(creado.costoCotizacion());
        assertEquals(1.0, creado.costoManoObra(), 1e-9);
    }

    private InsumoModel guardado(Long id) {
        var unidad = new UnidadMedidaModel(); unidad.setId(1L); unidad.setSimbolo("pz");
        return InsumoModel.builder().id(id).nombre("Asiento").conjunto(true).activo(true).unidadMedida(unidad).build();
    }

    @Test void listaConCuantosProductosYPlantillasLoUsan() {
        when(insumos.findByConjuntoTrueOrderByNombreAsc()).thenReturn(List.of(guardado(5L), guardado(6L)));
        when(insumos.contarProductosPorConjunto()).thenReturn(List.<Object[]>of(new Object[]{5L, 7L}));
        when(insumos.contarPlantillasPorConjunto()).thenReturn(List.<Object[]>of(new Object[]{5L, 2L}));
        var lista = servicio.listar();
        assertEquals(7L, lista.get(0).productos());
        assertEquals(2L, lista.get(0).plantillas());
        assertEquals(0L, lista.get(1).productos());
        assertTrue(lista.get(1).activo());
    }

    @Test void noDesactivaUnComplementoEnUso() {
        when(insumos.findByIdForUpdate(5L)).thenReturn(Optional.of(guardado(5L)));
        when(insumos.contarProductosPorConjunto()).thenReturn(List.<Object[]>of(new Object[]{5L, 3L}));
        assertThrows(ValidationException.class, () -> servicio.cambiarEstado(5L, false));
        verify(insumos, never()).saveAndFlush(any());
    }

    @Test void desactivaYReactivaSinUso() {
        when(insumos.findByIdForUpdate(6L)).thenReturn(Optional.of(guardado(6L)));
        when(insumos.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        assertFalse(servicio.cambiarEstado(6L, false).activo());
        assertTrue(servicio.cambiarEstado(6L, true).activo());
    }

    @Test void noCambiaEstadoDeInsumosDirectos() {
        when(insumos.findByIdForUpdate(8L)).thenReturn(Optional.of(InsumoModel.builder().id(8L).build()));
        assertThrows(com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException.class,
                () -> servicio.cambiarEstado(8L, false));
    }
}
