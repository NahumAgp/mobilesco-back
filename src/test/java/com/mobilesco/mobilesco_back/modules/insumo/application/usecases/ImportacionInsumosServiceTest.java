package com.mobilesco.mobilesco_back.modules.insumo.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.mobilesco.mobilesco_back.modules.almacen.application.usecases.AlmacenService;
import com.mobilesco.mobilesco_back.modules.almacen.domain.models.AlmacenModel;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.AlmacenResponseDTO;
import com.mobilesco.mobilesco_back.modules.insumo.application.usecases.ImportacionInsumosService.Accion;
import com.mobilesco.mobilesco_back.modules.insumo.application.usecases.ImportacionInsumosService.Fila;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoCreateDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoResponseDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoUpdateDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.tipoinsumo.domain.models.TipoInsumoModel;
import com.mobilesco.mobilesco_back.modules.tipoinsumo.infrastructure.out.persistence.repositories.TipoInsumoRepository;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.infrastructure.out.persistence.repositories.UnidadMedidaRepository;

@ExtendWith(MockitoExtension.class)
class ImportacionInsumosServiceTest {
    @Mock InsumoService insumoService;
    @Mock InsumoRepository insumoRepository;
    @Mock UnidadMedidaRepository unidadMedidaRepository;
    @Mock TipoInsumoRepository tipoInsumoRepository;
    @Mock AlmacenService almacenService;
    ImportacionInsumosService servicio;

    InsumoModel tubo;
    InsumoModel panel;
    InsumoModel silla;

    @BeforeEach
    void setUp() {
        servicio = new ImportacionInsumosService(insumoService, insumoRepository, unidadMedidaRepository,
                tipoInsumoRepository, almacenService);
        UnidadMedidaModel pieza = unidad(1, "PIEZA", "pz");
        UnidadMedidaModel metro = unidad(2, "METRO", "m");
        AlmacenModel generales = new AlmacenModel();
        generales.setId(9L);
        generales.setNombre("Generales");
        tubo = InsumoModel.builder().id(30L).codigo("750000000001").nombre("Tubo").descripcion("Tubo 1 pulgada")
                .tipoInsumo("HE").unidadMedida(metro).almacen(generales).ubicacion("A1").stockActual(10.0)
                .stockMinimo(5.0).costoCotizacion(33.25).build();
        panel = InsumoModel.builder().id(31L).codigo("750000000002").nombre("Panel").unidadMedida(pieza)
                .almacen(generales).stockActual(4.0).stockMinimo(1.0).costoCotizacion(245.3).build();
        silla = InsumoModel.builder().id(32L).codigo("C26-SILLA").nombre("Paleta armada").unidadMedida(pieza)
                .conjunto(true).build();
        lenient().when(insumoRepository.findAll()).thenReturn(List.of(tubo, panel, silla));
        lenient().when(unidadMedidaRepository.findByEstado(true)).thenReturn(List.of(pieza, metro));
        lenient().when(tipoInsumoRepository.findByActivoTrueOrderByNombreAsc())
                .thenReturn(List.of(tipo("C", "CARPINTERIA"), tipo("HE", "HERRAJES")));
        AlmacenResponseDTO almacen = new AlmacenResponseDTO();
        almacen.setId(9L);
        almacen.setNombre("Generales");
        AlmacenResponseDTO carpinteria = new AlmacenResponseDTO();
        carpinteria.setId(10L);
        carpinteria.setNombre("Carpintería");
        lenient().when(almacenService.listar(true)).thenReturn(List.of(almacen, carpinteria));
        permisos("ACTION_INVENTORY_CREATE", "ACTION_INVENTORY_EDIT", "ACTION_STOCK_ADJUSTMENTS", "ACTION_INSUMOS_COSTS");
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void laPlantillaTraeLasColumnasDelAltaYLasListas() throws Exception {
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(servicio.plantilla(false)))) {
            Row encabezado = libro.getSheet("Insumos").getRow(0);
            assertEquals("Código", encabezado.getCell(0).getStringCellValue());
            assertEquals("Nombre *", encabezado.getCell(1).getStringCellValue());
            assertEquals("Stock mínimo", encabezado.getCell(10).getStringCellValue());
            assertEquals("Costo de cotización", encabezado.getCell(11).getStringCellValue());
            Sheet listas = libro.getSheet("Listas");
            assertEquals("CARPINTERIA", listas.getRow(1).getCell(0).getStringCellValue());
            assertEquals("METRO", listas.getRow(1).getCell(2).getStringCellValue());
            assertEquals("Generales", listas.getRow(1).getCell(4).getStringCellValue());
            assertEquals("Carpintería", listas.getRow(2).getCell(4).getStringCellValue());
            assertEquals(0, libro.getSheet("Insumos").getLastRowNum());
            assertTrue(libro.getSheet("Insumos").getDataValidations().size() >= 3);
        }
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(servicio.plantilla(true)))) {
            Sheet hoja = libro.getSheet("Insumos");
            assertEquals(2, hoja.getLastRowNum(), "sin el complemento fabricado");
            Row panelRow = hoja.getRow(1);
            assertEquals("Panel", panelRow.getCell(1).getStringCellValue());
            Row tuboRow = hoja.getRow(2);
            assertEquals("HERRAJES", tuboRow.getCell(3).getStringCellValue());
            assertEquals("Generales", tuboRow.getCell(5).getStringCellValue());
            assertEquals(33.25, tuboRow.getCell(11).getNumericCellValue(), 1e-9);
        }
    }

    @Test
    void asignaCadaInsumoAlAlmacenIndicadoEnSuFila() throws Exception {
        byte[] archivo = archivo(
                new Object[]{null, "Bisagra", null, null, "PIEZA", "Generales"},
                new Object[]{null, "Barniz", null, null, "PIEZA", "Carpintería"});
        InsumoResponseDTO creado = new InsumoResponseDTO();
        creado.setId(99L);
        when(insumoService.crear(any())).thenReturn(creado);

        var resultado = servicio.procesar(multipart(archivo), true, false);

        assertEquals(2, resultado.aplicados());
        ArgumentCaptor<InsumoCreateDTO> altas = ArgumentCaptor.forClass(InsumoCreateDTO.class);
        verify(insumoService, org.mockito.Mockito.times(2)).crear(altas.capture());
        assertEquals(9L, altas.getAllValues().get(0).getAlmacenId());
        assertEquals(10L, altas.getAllValues().get(1).getAlmacenId());
    }

    @Test
    void laVistaPreviaDiceQueSeCreaQueCambiaYQueErroresHay() throws Exception {
        byte[] archivo = archivo(
                new Object[]{null, "Tornillo pija 1 1/2", "Caja de 100", "herrajes", "pz", "Generales", "Anaquel A", "2", "3", 500, 100, 0.25},
                new Object[]{"750000000001", null, null, null, null, null, null, null, null, 12, 10, null},
                new Object[]{null, "tubo", null, null, null, null, null, null, null, null, 7, null},
                new Object[]{"NOEXISTE", "Algo", null, null, "pz", null, null, null, null, null, null, null},
                new Object[]{null, "Sin unidad", null, null, null, null, null, null, null, null, null, null},
                new Object[]{"750000000002", "Panel", null, null, "PIEZA", null, null, null, null, 4, 1, 245.3},
                new Object[]{null, "Galón de thinner", null, null, "Galones", null, null, null, null, null, null, null},
                new Object[]{null, "Grapa", null, null, "pz", null, null, null, null, "-3", null, null},
                new Object[]{"C26-SILLA", null, null, null, null, null, null, null, null, null, 2, null});

        var vista = servicio.procesar(multipart(archivo), false, false);

        assertEquals(9, vista.renglones());
        Fila nuevo = vista.filas().get(0);
        assertEquals(Accion.NUEVO, nuevo.accion());
        assertEquals(2, nuevo.numero());
        assertTrue(nuevo.cambios().get(0).contains("500"));
        Fila cambia = vista.filas().get(1);
        assertEquals(Accion.ACTUALIZA, cambia.accion());
        assertEquals(List.of("Stock mínimo: 5 → 10"), cambia.cambios());
        assertTrue(cambia.avisos().get(0).contains("Ajustar existencias"));
        assertTrue(vista.filas().get(2).errores().get(0).contains("repetido"));
        assertTrue(vista.filas().get(3).errores().get(0).contains("No existe un insumo con el código NOEXISTE"));
        assertTrue(vista.filas().get(4).errores().contains("Falta la unidad de medida"));
        assertEquals(Accion.SIN_CAMBIOS, vista.filas().get(5).accion());
        assertTrue(vista.filas().get(6).errores().get(0).startsWith("Unidad de medida inexistente"));
        assertTrue(vista.filas().get(7).errores().contains("El stock actual no puede ser negativo"));
        assertTrue(vista.filas().get(8).errores().get(0).contains("complemento fabricado"));
        assertEquals(1, vista.nuevos());
        assertEquals(1, vista.actualizados());
        assertEquals(1, vista.sinCambios());
        assertEquals(6, vista.errores());
        verify(insumoService, never()).crear(any());
        verify(insumoService, never()).actualizar(anyLong(), any());
    }

    @Test
    void importaCreandoYActualizandoConAjusteDeKardexYCosto() throws Exception {
        byte[] archivo = archivo(
                new Object[]{null, "Tornillo pija 1 1/2", "Caja de 100", "HERRAJES", "PIEZA", "Generales", "Anaquel A", "2", "3", 500, 100, 0.25},
                new Object[]{"750000000001", null, null, null, null, null, "B4", null, null, 12, 10, 35},
                new Object[]{"750000000002", null, null, null, null, null, null, null, null, 1.5, null, null});
        InsumoResponseDTO creado = new InsumoResponseDTO();
        creado.setId(99L);
        when(insumoService.crear(any())).thenReturn(creado);

        var resultado = servicio.procesar(multipart(archivo), true, true);

        assertEquals(3, resultado.aplicados());
        ArgumentCaptor<InsumoCreateDTO> alta = ArgumentCaptor.forClass(InsumoCreateDTO.class);
        verify(insumoService).crear(alta.capture());
        assertEquals("HE", alta.getValue().getTipoInsumo());
        assertEquals(1L, alta.getValue().getUnidadMedidaId());
        assertEquals(9L, alta.getValue().getAlmacenId());
        assertEquals(500.0, alta.getValue().getStockActual());
        assertEquals(100.0, alta.getValue().getStockMinimo());
        assertEquals("2", alta.getValue().getFila());
        verify(insumoService).actualizarCostoCotizacion(99L, 0.25);

        ArgumentCaptor<InsumoUpdateDTO> cambio = ArgumentCaptor.forClass(InsumoUpdateDTO.class);
        verify(insumoService).actualizar(eq(30L), cambio.capture());
        assertEquals("Tubo", cambio.getValue().getNombre());
        assertEquals("Tubo 1 pulgada", cambio.getValue().getDescripcion(), "las celdas vacías no borran");
        assertEquals("B4", cambio.getValue().getUbicacion());
        assertEquals(10.0, cambio.getValue().getStockMinimo());
        assertEquals(2L, cambio.getValue().getUnidadMedidaId());
        assertEquals("HE", cambio.getValue().getTipoInsumo());
        verify(insumoService).ajustarStock(30L, 2.0, "ENTRADA", ImportacionInsumosService.MOTIVO_AJUSTE);
        verify(insumoService).actualizarCostoCotizacion(30L, 35.0);
        // Primero la existencia y luego el mínimo nuevo, para no disparar un aviso de stock mínimo falso.
        InOrder orden = inOrder(insumoService);
        orden.verify(insumoService).ajustarStock(30L, 2.0, "ENTRADA", ImportacionInsumosService.MOTIVO_AJUSTE);
        orden.verify(insumoService).actualizar(eq(30L), any(InsumoUpdateDTO.class));

        // Panel: solo cambia la existencia, sin tocar sus datos.
        verify(insumoService, never()).actualizar(eq(31L), any());
        verify(insumoService).ajustarStock(31L, 2.5, "SALIDA", ImportacionInsumosService.MOTIVO_AJUSTE);
    }

    @Test
    void sinPermisoDeCostosNiStockNoLosTocaYUnFalloNoDetieneLosDemas() throws Exception {
        permisos("ACTION_INVENTORY_CREATE", "ACTION_INVENTORY_EDIT");
        byte[] archivo = archivo(
                new Object[]{null, "Nuevo uno", null, null, "pz", null, null, null, null, null, null, 9},
                new Object[]{null, "Nuevo dos", null, null, "pz", null, null, null, null, null, null, null},
                new Object[]{"750000000001", null, null, null, null, null, null, null, null, 20, null, 40});
        InsumoResponseDTO creado = new InsumoResponseDTO();
        creado.setId(100L);
        when(insumoService.crear(any()))
                .thenThrow(new ValidationException("Ya existe un insumo con el nombre: Nuevo uno"))
                .thenReturn(creado);

        var resultado = servicio.procesar(multipart(archivo), true, true);

        assertEquals(1, resultado.aplicados());
        assertEquals(Accion.ERROR, resultado.filas().get(0).accion());
        assertTrue(resultado.filas().get(0).errores().get(0).contains("Ya existe"));
        assertTrue(resultado.filas().get(0).avisos().get(0).contains("permiso de costos"));
        assertEquals(Accion.NUEVO, resultado.filas().get(1).accion());
        Fila tuboFila = resultado.filas().get(2);
        assertEquals(Accion.SIN_CAMBIOS, tuboFila.accion());
        assertEquals(2, tuboFila.avisos().size());
        verify(insumoService, never()).ajustarStock(anyLong(), anyDouble(), anyString(), anyString());
        verify(insumoService, never()).actualizarCostoCotizacion(anyLong(), any());
    }

    @Test
    void rechazaArchivosSinLaPlantilla() throws Exception {
        assertThrows(BadRequestException.class, () -> servicio.procesar(
                new MockMultipartFile("archivo", "insumos.csv", "text/csv", "a".getBytes()), false, false));
        byte[] otro;
        try (var libro = new XSSFWorkbook(); var salida = new ByteArrayOutputStream()) {
            libro.createSheet("Hoja1").createRow(0).createCell(0).setCellValue("Producto");
            libro.write(salida);
            otro = salida.toByteArray();
        }
        var error = assertThrows(BadRequestException.class, () -> servicio.procesar(multipart(otro), false, false));
        assertNotNull(error.getMessage());
        assertTrue(error.getMessage().contains("Nombre *"));
    }

    // ------------------------------------------------------------------ apoyo

    /** Llena la plantilla real con renglones (Integer/Double como número, String como texto). */
    private byte[] archivo(Object[]... renglones) throws Exception {
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(servicio.plantilla(false)));
             var salida = new ByteArrayOutputStream()) {
            Sheet hoja = libro.getSheet("Insumos");
            for (int r = 0; r < renglones.length; r++) {
                Row row = hoja.createRow(r + 1);
                for (int c = 0; c < renglones[r].length; c++) {
                    Object v = renglones[r][c];
                    if (v instanceof Number n) row.createCell(c).setCellValue(n.doubleValue());
                    else if (v != null) row.createCell(c).setCellValue(v.toString());
                }
            }
            libro.write(salida);
            return salida.toByteArray();
        }
    }

    private static MockMultipartFile multipart(byte[] contenido) {
        return new MockMultipartFile("archivo", "insumos.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", contenido);
    }

    private static void permisos(String... autoridades) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("ana", "x", autoridades));
    }

    private static UnidadMedidaModel unidad(long id, String nombre, String simbolo) {
        UnidadMedidaModel unidad = new UnidadMedidaModel();
        unidad.setId(id);
        unidad.setNombre(nombre);
        unidad.setSimbolo(simbolo);
        unidad.setEstado(true);
        return unidad;
    }

    private static TipoInsumoModel tipo(String codigo, String nombre) {
        TipoInsumoModel tipo = new TipoInsumoModel();
        tipo.setCodigo(codigo);
        tipo.setNombre(nombre);
        return tipo;
    }
}
