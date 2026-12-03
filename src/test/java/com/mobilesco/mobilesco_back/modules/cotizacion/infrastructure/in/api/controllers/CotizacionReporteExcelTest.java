package com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.in.api.controllers;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;

import com.mobilesco.mobilesco_back.modules.cotizacion.application.usecases.CotizacionService;
import com.mobilesco.mobilesco_back.modules.cotizacion.application.usecases.CotizacionWhatsAppService;
import com.mobilesco.mobilesco_back.modules.cotizacion.application.usecases.FleteService;
import com.mobilesco.mobilesco_back.modules.cotizacion.domain.models.EstadoCotizacion;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.in.api.dtos.CotizacionResponseDTO;

class CotizacionReporteExcelTest {
    @Test
    void exportaCotizacionesConImporteNumerico() throws Exception {
        var cotizaciones = mock(CotizacionService.class);
        var controlador = new CotizacionController(cotizaciones, mock(CotizacionWhatsAppService.class), mock(FleteService.class),
                mock(com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases.PedidoVentaService.class));
        var item = CotizacionResponseDTO.builder().folio("COT-2026-00007")
                .clienteNombre("Colegio Norte").fechaEmision(LocalDate.of(2026, 11, 23))
                .fechaVencimiento(LocalDate.of(2026, 12, 8)).estado(EstadoCotizacion.PENDIENTE)
                .total(new BigDecimal("1500.50")).build();
        when(cotizaciones.listar(isNull(), isNull(), isNull(), isNull(), isNull(), isNull(), any()))
                .thenReturn(new PageImpl<>(List.of(item)));

        var respuesta = controlador.reporteExcel(null, null, null, null, null, null);

        assertNotNull(respuesta.getBody());
        try (var libro = new XSSFWorkbook(new ByteArrayInputStream(respuesta.getBody()))) {
            var hoja = libro.getSheet("Cotizaciones");
            assertEquals("COT-2026-00007", hoja.getRow(1).getCell(0).getStringCellValue());
            assertEquals(1500.50, hoja.getRow(1).getCell(5).getNumericCellValue());
        }
    }
}
