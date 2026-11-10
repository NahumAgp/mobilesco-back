package com.mobilesco.mobilesco_back.modules.compra.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;

import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.CompraReporteFilaDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;

class CompraReporteServiceTest {

    @Test
    void usaLosFiltrosDeLaTablaSinLimiteDePagina() {
        CompraRepository repository = mock(CompraRepository.class);
        CompraReporteService service = new CompraReporteService(repository);
        ProveedorModel proveedor = new ProveedorModel();
        proveedor.setRazonSocial("Proveedor Uno");
        CompraModel compra = CompraModel.builder()
                .id(42L).folio("COMP-42").fechaCompra(LocalDate.of(2026, 11, 8))
                .proveedor(proveedor)
                .metodoPago("Transferencia").total(1234.50).estado("RECIBIDA").build();
        when(repository.buscarPaginado(any(), any(), any(), any(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(compra)));

        List<CompraReporteFilaDTO> filas = service.listarFilas(
                "  COMP  ", "RECIBIDA", "Proveedor Uno",
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).buscarPaginado(eq("COMP"), eq("RECIBIDA"), eq("Proveedor Uno"),
                eq(LocalDate.of(2026, 11, 1)), eq(LocalDate.of(2026, 11, 30)), pageable.capture());
        assertTrue(pageable.getValue().isUnpaged());
        assertTrue(pageable.getValue().getSort().isSorted());
        assertEquals(42L, filas.getFirst().id());
        assertEquals("Proveedor Uno", filas.getFirst().proveedorRazonSocial());
        assertEquals("Recibida", filas.getFirst().estado());
    }

    @Test
    void excelConservaFechaYTotalComoNumeros() throws Exception {
        CompraReporteService service = new CompraReporteService(mock(CompraRepository.class));
        byte[] bytes = service.generarExcel(List.of(new CompraReporteFilaDTO(
                42L, "COMP-42", LocalDate.of(2026, 11, 8), "Proveedor Uno",
                "Transferencia", 1234.50, "RECIBIDA")));

        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            var sheet = workbook.getSheet("Compras");
            assertEquals(4, sheet.getLastRowNum());
            assertEquals("Estado", sheet.getRow(3).getCell(6).getStringCellValue());
            assertTrue(workbook.getAllPictures().size() > 0);
            var row = sheet.getRow(4);
            assertEquals(42, row.getCell(0).getNumericCellValue());
            assertEquals(CellType.NUMERIC, row.getCell(2).getCellType());
            assertTrue(DateUtil.isCellDateFormatted(row.getCell(2)));
            assertEquals(LocalDate.of(2026, 11, 8), row.getCell(2).getLocalDateTimeCellValue().toLocalDate());
            assertEquals(CellType.NUMERIC, row.getCell(5).getCellType());
            assertEquals(1234.50, row.getCell(5).getNumericCellValue());
        }
    }
}
