package com.mobilesco.mobilesco_back.modules.compra.application.usecases;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.CompraReporteFilaDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.sort.TypeSafeSorts;
import com.mobilesco.mobilesco_back.modules.shared.infrastructure.excel.ExcelReportBuilder;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CompraReporteService {

    private final CompraRepository compraRepository;

    @Transactional(readOnly = true)
    public List<CompraReporteFilaDTO> listarFilas(
            String busqueda, String estado, String proveedor, LocalDate fechaInicio, LocalDate fechaFin) {
        Pageable sinPaginacion = Pageable.unpaged(
                TypeSafeSorts.descWithId(CompraModel.class, CompraModel::getFechaCompra, CompraModel::getId));
        return compraRepository.buscarPaginado(
                        normalizar(busqueda), normalizar(estado), normalizar(proveedor),
                        fechaInicio, fechaFin, sinPaginacion)
                .getContent().stream()
                .map(compra -> new CompraReporteFilaDTO(
                        compra.getId(), compra.getFolio(), compra.getFechaCompra(),
                        compra.getProveedor().getRazonSocial(), compra.getMetodoPago(),
                        compra.getTotal(), nombreEstado(compra.getEstado())))
                .toList();
    }

    public byte[] generarExcel(List<CompraReporteFilaDTO> filas) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Compras");
            sheet.createRow(0).setHeightInPoints(34);
            sheet.createRow(1).setHeightInPoints(24);
            sheet.createRow(2).setHeightInPoints(8);
            ExcelReportBuilder.addDocumentLogo(workbook, sheet, 0, 0, 2, 2);
            sheet.getRow(0).createCell(3).setCellValue("Reporte global de compras");
            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFillForegroundColor(IndexedColors.DARK_GREEN.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);

            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.createDataFormat().getFormat("dd/mm/yyyy"));
            CellStyle moneyStyle = workbook.createCellStyle();
            moneyStyle.setDataFormat(workbook.createDataFormat().getFormat("$#,##0.00"));

            String[] columns = {"ID", "Folio", "Fecha", "Proveedor", "Método de pago", "Total", "Estado"};
            Row header = sheet.createRow(3);
            for (int column = 0; column < columns.length; column++) {
                var cell = header.createCell(column);
                cell.setCellValue(columns[column]);
                cell.setCellStyle(headerStyle);
            }

            for (int index = 0; index < filas.size(); index++) {
                CompraReporteFilaDTO fila = filas.get(index);
                Row row = sheet.createRow(index + 4);
                if (fila.id() != null) row.createCell(0).setCellValue(fila.id());
                row.createCell(1).setCellValue(valor(fila.folio()));
                if (fila.fechaCompra() != null) {
                    var dateCell = row.createCell(2);
                    dateCell.setCellValue(Date.valueOf(fila.fechaCompra()));
                    dateCell.setCellStyle(dateStyle);
                }
                row.createCell(3).setCellValue(valor(fila.proveedorRazonSocial()));
                row.createCell(4).setCellValue(valor(fila.metodoPago()));
                if (fila.total() != null) {
                    var moneyCell = row.createCell(5);
                    moneyCell.setCellValue(fila.total());
                    moneyCell.setCellStyle(moneyStyle);
                }
                row.createCell(6).setCellValue(valor(fila.estado()));
            }

            int[] widths = {12, 22, 16, 42, 25, 20, 20};
            for (int column = 0; column < widths.length; column++) sheet.setColumnWidth(column, widths[column] * 256);
            sheet.createFreezePane(0, 4);
            sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(3, Math.max(filas.size() + 3, 4), 0, columns.length - 1));
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo generar el reporte de compras", e);
        }
    }

    private String normalizar(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String valor(String value) {
        return value == null ? "" : value;
    }

    private String nombreEstado(String estado) {
        if (estado == null) return "";
        return switch (estado) {
            case "BORRADOR" -> "Borrador";
            case "PENDIENTE" -> "Pendiente";
            case "RECIBIDA_PARCIAL" -> "Recibida parcialmente";
            case "RECIBIDA" -> "Recibida";
            case "CANCELADA" -> "Cancelada";
            default -> estado;
        };
    }
}
