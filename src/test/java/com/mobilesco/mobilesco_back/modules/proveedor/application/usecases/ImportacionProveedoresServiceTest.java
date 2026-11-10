package com.mobilesco.mobilesco_back.modules.proveedor.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.util.List;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;
import com.mobilesco.mobilesco_back.modules.proveedor.infrastructure.out.persistence.repositories.ProveedorRepository;
import com.mobilesco.mobilesco_back.modules.tipoinsumo.domain.models.TipoInsumoModel;
import com.mobilesco.mobilesco_back.modules.tipoinsumo.infrastructure.out.persistence.repositories.TipoInsumoRepository;

import jakarta.validation.Validation;

class ImportacionProveedoresServiceTest {
    @Test
    void previsualizaErroresPorFilaEImportaSoloValidas() throws Exception {
        ProveedorService proveedorService = mock(ProveedorService.class);
        ProveedorRepository proveedores = mock(ProveedorRepository.class);
        TipoInsumoRepository tipos = mock(TipoInsumoRepository.class);
        TipoInsumoModel tipo = new TipoInsumoModel();
        tipo.setCodigo("MADERA");
        when(tipos.findByActivoTrueOrderByNombreAsc()).thenReturn(List.of(tipo));
        ProveedorModel existente = new ProveedorModel();
        existente.setRfc("EXI010101AAA");
        existente.setRazonSocial("Existente");
        when(proveedores.findAll()).thenReturn(List.of(existente));

        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var servicio = new ImportacionProveedoresService(proveedorService, proveedores, tipos, factory.getValidator());
            byte[] plantilla = servicio.plantilla();
            byte[] contenido;
            try (var libro = new XSSFWorkbook(new java.io.ByteArrayInputStream(plantilla));
                 var salida = new ByteArrayOutputStream()) {
                assertEquals("Tipo insumo (codigo)", libro.getSheetAt(0).getRow(0).getCell(5).getStringCellValue());
                assertEquals("MADERA", libro.getSheetAt(1).getRow(1).getCell(0).getStringCellValue());
                agregar(libro, 1, "Nuevo", "NUE010101AAA", "MADERA", "5512345678");
                agregar(libro, 2, "Duplicado", "EXI010101AAA", "MADERA", "5512345678");
                agregar(libro, 3, "Sin tipo", "SIN010101AAA", "INVALIDO", "5512345678");
                libro.write(salida);
                contenido = salida.toByteArray();
            }
            var archivo = new MockMultipartFile("archivo", "proveedores.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", contenido);
            var vista = servicio.procesar(archivo, false);
            assertEquals(1, vista.validas());
            assertEquals(2, vista.errores());
            assertEquals(0, vista.importadas());
            assertEquals(3, vista.filas().get(1).numero());
            assertTrue(vista.filas().get(1).errores().contains("RFC duplicado"));
            assertTrue(vista.filas().get(2).errores().contains("Tipo de insumo inexistente o inactivo"));

            var resultado = servicio.procesar(archivo, true);
            assertEquals(1, resultado.importadas());
            verify(proveedorService, times(1)).crear(any());
        }
    }

    private void agregar(XSSFWorkbook libro, int numero, String razon, String rfc, String tipo, String telefono) {
        var fila = libro.getSheetAt(0).createRow(numero);
        fila.createCell(0).setCellValue(razon);
        fila.createCell(1).setCellValue(rfc);
        fila.createCell(2).setCellValue("Contacto");
        fila.createCell(5).setCellValue(tipo);
        fila.createCell(6).setCellValue(telefono);
        fila.createCell(7).setCellValue("contacto@ejemplo.com");
    }
}
