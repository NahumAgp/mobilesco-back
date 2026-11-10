package com.mobilesco.mobilesco_back.modules.proveedor.application.usecases;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.mobilesco.mobilesco_back.modules.proveedor.infrastructure.in.api.dtos.ProveedorCreateDTO;
import com.mobilesco.mobilesco_back.modules.proveedor.infrastructure.out.persistence.repositories.ProveedorRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;
import com.mobilesco.mobilesco_back.modules.tipoinsumo.infrastructure.out.persistence.repositories.TipoInsumoRepository;

import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ImportacionProveedoresService {
    private static final List<String> COLUMNAS = List.of(
            "Razon social", "RFC", "Nombre contacto", "Apellido paterno", "Apellido materno",
            "Tipo insumo (codigo)", "Telefono", "Correo", "Estado", "Ciudad", "Colonia",
            "Calle", "Numero exterior", "Numero interior", "Codigo postal", "Calificacion");
    private static final int MAX_FILAS = 2000;
    private final ProveedorService proveedorService;
    private final ProveedorRepository proveedorRepository;
    private final TipoInsumoRepository tipoInsumoRepository;
    private final Validator validator;

    public record Fila(int numero, String razonSocial, String rfc, List<String> errores) {
        public boolean valida() { return errores.isEmpty(); }
    }
    public record Resultado(int validas, int errores, int importadas, List<Fila> filas) {}
    private record Candidata(int numero, ProveedorCreateDTO proveedor, List<String> errores) {}

    public byte[] plantilla() {
        try (var libro = new XSSFWorkbook(); var salida = new ByteArrayOutputStream()) {
            var hoja = libro.createSheet("Proveedores");
            var cabecera = hoja.createRow(0);
            for (int i = 0; i < COLUMNAS.size(); i++) {
                cabecera.createCell(i).setCellValue(COLUMNAS.get(i));
                hoja.setColumnWidth(i, Math.min(35, Math.max(18, COLUMNAS.get(i).length() + 3)) * 256);
            }
            hoja.createFreezePane(0, 1);
            var tipos = libro.createSheet("Tipos de insumo");
            tipos.createRow(0).createCell(0).setCellValue("Codigo valido para la columna Tipo insumo (codigo)");
            int fila = 1;
            for (var tipo : tipoInsumoRepository.findByActivoTrueOrderByNombreAsc()) {
                tipos.createRow(fila++).createCell(0).setCellValue(tipo.getCodigo());
            }
            tipos.setColumnWidth(0, 50 * 256);
            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new BadRequestException("No se pudo generar la plantilla de proveedores");
        }
    }

    public Resultado procesar(MultipartFile archivo, boolean importar) {
        if (archivo == null || archivo.isEmpty() || archivo.getOriginalFilename() == null
                || !archivo.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".xlsx")
                || archivo.getSize() > 5_000_000) {
            throw new BadRequestException("Selecciona un archivo .xlsx de hasta 5 MB");
        }
        var existentesRfc = new HashSet<String>();
        var existentesRazon = new HashSet<String>();
        proveedorRepository.findAll().forEach(p -> {
            existentesRfc.add(clave(p.getRfc()));
            existentesRazon.add(clave(p.getRazonSocial()));
        });
        var tipos = new HashSet<String>();
        tipoInsumoRepository.findByActivoTrueOrderByNombreAsc().forEach(t -> tipos.add(clave(t.getCodigo())));
        var vistosRfc = new HashSet<String>();
        var vistosRazon = new HashSet<String>();
        var candidatas = new ArrayList<Candidata>();
        try (var libro = new XSSFWorkbook(archivo.getInputStream())) {
            var hoja = libro.getSheetAt(0);
            if (hoja == null || hoja.getLastRowNum() > MAX_FILAS) {
                throw new BadRequestException("La plantilla admite hasta " + MAX_FILAS + " proveedores");
            }
            var formato = new DataFormatter(Locale.forLanguageTag("es-MX"));
            var encabezado = hoja.getRow(0);
            if (encabezado == null) throw new BadRequestException("Falta la fila de encabezados");
            for (int i = 0; i < COLUMNAS.size(); i++) {
                if (!COLUMNAS.get(i).equalsIgnoreCase(valor(encabezado, i, formato))) {
                    throw new BadRequestException("Encabezado inválido en columna " + (i + 1) + ": se esperaba " + COLUMNAS.get(i));
                }
            }
            for (int n = 1; n <= hoja.getLastRowNum(); n++) {
                var fila = hoja.getRow(n);
                if (fila == null || Arrays.stream(new int[]{0,1,2,5,6,7}).allMatch(i -> valor(fila, i, formato).isBlank())) continue;
                var dto = mapear(fila, formato);
                var errores = new ArrayList<String>();
                validator.validate(dto).forEach(e -> errores.add(e.getMessage()));
                String rfc = clave(dto.getRfc());
                String razon = clave(dto.getRazonSocial());
                if (!rfc.isEmpty() && (!vistosRfc.add(rfc) || existentesRfc.contains(rfc))) errores.add("RFC duplicado");
                if (!razon.isEmpty() && (!vistosRazon.add(razon) || existentesRazon.contains(razon))) errores.add("Razón social duplicada");
                if (!tipos.contains(clave(dto.getTipoInsumo()))) errores.add("Tipo de insumo inexistente o inactivo");
                candidatas.add(new Candidata(n + 1, dto, errores));
            }
        } catch (IOException | RuntimeException e) {
            if (e instanceof BadRequestException bad) throw bad;
            throw new BadRequestException("El archivo no es una plantilla .xlsx válida");
        }
        var resultados = new ArrayList<Fila>();
        int importadas = 0;
        for (var candidata : candidatas) {
            var errores = new ArrayList<>(candidata.errores());
            if (importar && errores.isEmpty()) {
                try {
                    proveedorService.crear(candidata.proveedor());
                    importadas++;
                } catch (RuntimeException e) {
                    errores.add(e.getMessage() == null ? "No se pudo crear el proveedor" : e.getMessage());
                }
            }
            resultados.add(new Fila(candidata.numero(), candidata.proveedor().getRazonSocial(),
                    candidata.proveedor().getRfc(), errores));
        }
        int validas = (int) resultados.stream().filter(Fila::valida).count();
        return new Resultado(validas, resultados.size() - validas, importadas, resultados);
    }

    private ProveedorCreateDTO mapear(Row fila, DataFormatter formato) {
        var dto = new ProveedorCreateDTO();
        dto.setRazonSocial(valor(fila, 0, formato));
        dto.setRfc(valor(fila, 1, formato).toUpperCase(Locale.ROOT));
        dto.setNombre(valor(fila, 2, formato));
        dto.setApellidoPaterno(valor(fila, 3, formato));
        dto.setApellidoMaterno(valor(fila, 4, formato));
        dto.setTipoInsumo(valor(fila, 5, formato));
        dto.setTelefono(valor(fila, 6, formato));
        dto.setCorreo(valor(fila, 7, formato));
        dto.setEstado(valor(fila, 8, formato));
        dto.setCiudad(valor(fila, 9, formato));
        dto.setColonia(valor(fila, 10, formato));
        dto.setCalle(valor(fila, 11, formato));
        dto.setNumeroExterior(valor(fila, 12, formato));
        dto.setNumeroInterior(valor(fila, 13, formato));
        dto.setCodigoPostal(valor(fila, 14, formato));
        String calificacion = valor(fila, 15, formato);
        if (!calificacion.isBlank()) {
            try { dto.setCalificacionProveedor(new BigDecimal(calificacion)); }
            catch (NumberFormatException ignored) { dto.setCalificacionProveedor(BigDecimal.valueOf(-1)); }
        }
        return dto;
    }

    private String valor(Row fila, int columna, DataFormatter formato) {
        return fila == null || fila.getCell(columna) == null ? "" : formato.formatCellValue(fila.getCell(columna)).trim();
    }

    private String clave(String valor) {
        return valor == null ? "" : valor.trim().toUpperCase(Locale.ROOT);
    }
}
