/*
 * PATH (direccion): mobilesco-back/src/main/java/com/mobilesco/mobilesco_back/modules/insumo/application/usecases/ImportacionInsumosService.java
 * AUTOR: Nahum Aguilar
 * NOMBRE DE LA CLASE: ImportacionInsumosService
 * CONTEXTO: Alta y actualización masiva de insumos desde una plantilla de Excel.
 * NOTAS: Usa los mismos campos que el alta de insumo. Un renglón con código (o con un nombre que ya existe)
 *        actualiza ese insumo: las celdas vacías no cambian nada. Las existencias de un insumo que ya existe
 *        solo cambian con un ajuste de kardex y si se pide; el costo de cotización se guarda como captura manual.
 */
package com.mobilesco.mobilesco_back.modules.insumo.application.usecases;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationConstraint;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFDataValidationHelper;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.mobilesco.mobilesco_back.modules.almacen.application.usecases.AlmacenService;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoCreateDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoResponseDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.in.api.dtos.InsumoUpdateDTO;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;
import com.mobilesco.mobilesco_back.modules.tipoinsumo.domain.models.TipoInsumoModel;
import com.mobilesco.mobilesco_back.modules.tipoinsumo.infrastructure.out.persistence.repositories.TipoInsumoRepository;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;
import com.mobilesco.mobilesco_back.modules.unidadmedida.infrastructure.out.persistence.repositories.UnidadMedidaRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ImportacionInsumosService {

    public static final String HOJA = "Insumos";
    public static final String HOJA_LISTAS = "Listas";
    public static final String MOTIVO_AJUSTE = "Ajuste por carga de insumos desde Excel";

    /** Encabezados en el orden de la plantilla; la lectura los busca por texto, sin importar la posición. */
    static final String C_CODIGO = "Código";
    static final String C_NOMBRE = "Nombre *";
    static final String C_DESCRIPCION = "Descripción";
    static final String C_TIPO = "Tipo de insumo";
    static final String C_UNIDAD = "Unidad de medida *";
    static final String C_ALMACEN = "Almacén";
    static final String C_UBICACION = "Ubicación";
    static final String C_FILA = "Fila";
    static final String C_COLUMNA = "Columna";
    static final String C_STOCK = "Stock actual";
    static final String C_MINIMO = "Stock mínimo";
    static final String C_COSTO = "Costo de cotización";
    private static final String[] COLUMNAS = {C_CODIGO, C_NOMBRE, C_DESCRIPCION, C_TIPO, C_UNIDAD, C_ALMACEN,
            C_UBICACION, C_FILA, C_COLUMNA, C_STOCK, C_MINIMO, C_COSTO};
    private static final int[] ANCHOS = {18, 42, 42, 18, 20, 18, 16, 8, 9, 13, 13, 15};

    private static final int FILAS_MAXIMAS = 3000;
    private static final int FILAS_CON_LISTA = 3000;
    private static final long TAMANO_MAXIMO = 5_000_000;
    private static final double TOLERANCIA = 1e-6;

    private static final String P_CREAR = "ACTION_INVENTORY_CREATE";
    private static final String P_EDITAR = "ACTION_INVENTORY_EDIT";
    private static final String P_STOCK = "ACTION_STOCK_ADJUSTMENTS";
    private static final String P_COSTOS = "ACTION_INSUMOS_COSTS";

    private final InsumoService insumoService;
    private final InsumoRepository insumoRepository;
    private final UnidadMedidaRepository unidadMedidaRepository;
    private final TipoInsumoRepository tipoInsumoRepository;
    private final AlmacenService almacenService;

    public enum Accion { NUEVO, ACTUALIZA, SIN_CAMBIOS, ERROR }

    public record Fila(int numero, Accion accion, Long insumoId, String codigo, String nombre,
                       List<String> cambios, List<String> errores, List<String> avisos) {}

    public record Resultado(int renglones, int nuevos, int actualizados, int sinCambios, int errores,
                            int aplicados, boolean importado, List<Fila> filas) {}

    // ================================================================== plantilla

    /** Plantilla vacía, o con los insumos actuales para editarlos (sin complementos fabricados). */
    public byte[] plantilla(boolean conInsumos) {
        Catalogos cat = catalogos();
        try (XSSFWorkbook libro = new XSSFWorkbook(); ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
            libro.getFontAt(0).setFontName("Arial");
            Estilos estilos = new Estilos(libro);
            XSSFSheet hoja = libro.createSheet(HOJA);
            instrucciones(libro, estilos);
            listas(libro, estilos, cat);

            XSSFRow encabezado = hoja.createRow(0);
            encabezado.setHeightInPoints(30);
            for (int i = 0; i < COLUMNAS.length; i++) {
                Cell cell = encabezado.createCell(i);
                cell.setCellValue(COLUMNAS[i]);
                cell.setCellStyle(i == 0 ? estilos.encabezadoGris : estilos.encabezado);
                hoja.setColumnWidth(i, ANCHOS[i] * 256);
            }
            hoja.createFreezePane(2, 1);

            int fila = 1;
            if (conInsumos) {
                Map<String, String> nombreTipo = new HashMap<>();
                cat.tipos().forEach(t -> nombreTipo.put(clave(t.getCodigo()), t.getNombre()));
                List<InsumoModel> insumos = insumoRepository.findAll().stream()
                        .filter(i -> !i.isConjunto())
                        .sorted(Comparator.comparing((InsumoModel i) -> !Boolean.TRUE.equals(i.getActivo()))
                                .thenComparing(InsumoModel::getNombre, String.CASE_INSENSITIVE_ORDER))
                        .toList();
                for (InsumoModel i : insumos) {
                    XSSFRow row = hoja.createRow(fila++);
                    texto(row, 0, codigoVisible(i), estilos.texto);
                    texto(row, 1, i.getNombre(), estilos.texto);
                    texto(row, 2, i.getDescripcion(), estilos.texto);
                    String tipo = i.getTipoInsumo() == null ? null : nombreTipo.getOrDefault(clave(i.getTipoInsumo()), i.getTipoInsumo());
                    texto(row, 3, tipo, estilos.texto);
                    texto(row, 4, i.getUnidadMedida() == null ? null : i.getUnidadMedida().getNombre(), estilos.texto);
                    texto(row, 5, i.getAlmacen() == null ? null : i.getAlmacen().getNombre(), estilos.texto);
                    texto(row, 6, i.getUbicacion(), estilos.texto);
                    texto(row, 7, i.getFila(), estilos.texto);
                    texto(row, 8, i.getColumna(), estilos.texto);
                    numero(row, 9, i.getStockActual(), estilos.cantidad);
                    numero(row, 10, i.getStockMinimo(), estilos.cantidad);
                    numero(row, 11, i.getCostoCotizacion(), estilos.moneda);
                }
            }
            int ultima = Math.max(fila + 500, FILAS_CON_LISTA);
            lista(hoja, "Listas!$A$2:$A$" + (cat.tipos().size() + 1), 3, ultima, "Tipo de insumo",
                    "Elige un tipo de la lista (hoja «Listas»).");
            lista(hoja, "Listas!$C$2:$C$" + (cat.unidades().size() + 1), 4, ultima, "Unidad de medida",
                    "Elige una unidad de la lista (hoja «Listas»).");
            lista(hoja, "Listas!$E$2:$E$" + (cat.almacenes().size() + 1), 5, ultima, "Almacén",
                    "Elige un almacén de la lista (hoja «Listas»).");
            XSSFDataValidationHelper ayuda = new XSSFDataValidationHelper(hoja);
            for (int columna : new int[]{9, 10, 11}) {
                DataValidation v = ayuda.createValidation(
                        ayuda.createDecimalConstraint(DataValidationConstraint.OperatorType.GREATER_OR_EQUAL, "0", null),
                        new CellRangeAddressList(1, ultima, columna, columna));
                v.setShowErrorBox(true);
                v.createErrorBox(COLUMNAS[columna], "Escribe un número mayor o igual a 0.");
                hoja.addValidationData(v);
            }
            hoja.setAutoFilter(new CellRangeAddress(0, Math.max(1, fila - 1), 0, COLUMNAS.length - 1));
            libro.setActiveSheet(0);
            libro.write(salida);
            return salida.toByteArray();
        } catch (IOException e) {
            throw new BadRequestException("No se pudo generar la plantilla de insumos");
        }
    }

    private void instrucciones(XSSFWorkbook libro, Estilos e) {
        XSSFSheet hoja = libro.createSheet("Instrucciones");
        hoja.setDisplayGridlines(false);
        hoja.setColumnWidth(0, 3 * 256);
        hoja.setColumnWidth(1, 28 * 256);
        hoja.setColumnWidth(2, 100 * 256);
        String[][] lineas = {
                {"CARGA DE INSUMOS · MOBILESCO", "titulo"},
                {"Cómo llenarla", "seccion"},
                {"Un renglón por insumo", "En la hoja «Insumos». Las columnas con * son obligatorias para dar de alta."},
                {"Código", "Déjalo vacío para un insumo nuevo: el ERP le asigna su código de barras. Escríbelo para modificar uno que ya existe."},
                {"Nombre *", "Único en el catálogo. Si el nombre ya existe y no pusiste código, se modifica ese insumo."},
                {"Tipo, unidad, almacén", "Elige de las listas (hoja «Listas»). Sin almacén, el insumo nuevo queda en Generales."},
                {"Ubicación, fila, columna", "Dónde está físicamente en el almacén. Texto libre."},
                {"Stock actual", "Existencia inicial del insumo nuevo (queda en el kardex como «Stock inicial»)."},
                {"Stock mínimo", "Para la alerta de stock bajo. Si lo dejas vacío en un insumo nuevo queda en 0."},
                {"Costo de cotización", "Precio por unidad. Se guarda como captura manual (lo reemplaza la siguiente compra recibida)."},
                {"", ""},
                {"Insumos que ya existen", "seccion"},
                {"Celdas vacías", "No cambian nada: solo se modifica lo que escribas."},
                {"Stock actual", "Solo se ajusta si al cargar activas «Ajustar existencias». Queda en el kardex como ajuste."},
                {"Complementos fabricados", "No se modifican aquí; se editan en Complementos y conjuntos."},
                {"", ""},
                {"Cargar al ERP", "seccion"},
                {"Dónde", "Insumos › Carga desde Excel. Primero ves qué se crea, qué cambia y qué errores hay; después importas."},
                {"Permisos", "Crear y editar insumos; además ajustes de stock para existencias y costos de insumos para el costo."},
                {"", ""},
                {"Ejemplo de renglón", "seccion"},
                {"Código", "(vacío)"},
                {"Nombre *", "TORNILLO PIJA 1 1/2\""},
                {"Descripción", "Pija punta broca para lámina, caja de 100"},
                {"Tipo / unidad / almacén", "HERRAJES / PIEZA / Generales"},
                {"Ubicación / fila / columna", "Anaquel A / 2 / 3"},
                {"Stock actual / mínimo / costo", "500 / 100 / 0.25"},
        };
        int fila = 1;
        for (String[] l : lineas) {
            XSSFRow row = hoja.createRow(fila++);
            if ("titulo".equals(l[1])) {
                texto(row, 1, l[0], e.titulo);
            } else if ("seccion".equals(l[1])) {
                texto(row, 1, l[0], e.seccion);
                texto(row, 2, "", e.seccion);
            } else if (!l[0].isEmpty()) {
                texto(row, 1, l[0], e.negrita);
                texto(row, 2, l[1], e.ajustado);
            }
        }
    }

    private void listas(XSSFWorkbook libro, Estilos e, Catalogos cat) {
        XSSFSheet hoja = libro.createSheet(HOJA_LISTAS);
        String[] titulos = {"Tipos de insumo", "Código del tipo", "Unidades de medida", "Símbolo", "Almacenes"};
        XSSFRow encabezado = hoja.createRow(0);
        for (int i = 0; i < titulos.length; i++) {
            texto(encabezado, i, titulos[i], e.encabezado);
            hoja.setColumnWidth(i, 22 * 256);
        }
        int n = Math.max(cat.tipos().size(), Math.max(cat.unidades().size(), cat.almacenes().size()));
        for (int i = 0; i < n; i++) {
            XSSFRow row = hoja.createRow(i + 1);
            if (i < cat.tipos().size()) {
                texto(row, 0, cat.tipos().get(i).getNombre(), e.texto);
                texto(row, 1, cat.tipos().get(i).getCodigo(), e.texto);
            }
            if (i < cat.unidades().size()) {
                texto(row, 2, cat.unidades().get(i).getNombre(), e.texto);
                texto(row, 3, cat.unidades().get(i).getSimbolo(), e.texto);
            }
            if (i < cat.almacenes().size()) texto(row, 4, cat.almacenes().get(i).nombre(), e.texto);
        }
        hoja.createFreezePane(0, 1);
    }

    private static void lista(XSSFSheet hoja, String rango, int columna, int ultima, String titulo, String mensaje) {
        XSSFDataValidationHelper ayuda = new XSSFDataValidationHelper(hoja);
        DataValidation v = ayuda.createValidation(ayuda.createFormulaListConstraint(rango),
                new CellRangeAddressList(1, ultima, columna, columna));
        v.setShowErrorBox(true);
        v.setErrorStyle(DataValidation.ErrorStyle.WARNING);
        v.createErrorBox(titulo, mensaje);
        v.setEmptyCellAllowed(true);
        hoja.addValidationData(v);
    }

    // ================================================================== lectura

    /** Lee el archivo; con {@code importar} crea y actualiza los renglones válidos, cada uno por separado. */
    public Resultado procesar(MultipartFile archivo, boolean importar, boolean ajustarExistencias) {
        validarArchivo(archivo);
        Catalogos cat = catalogos();
        Permisos permisos = permisos();
        List<Renglon> renglones = leer(archivo);

        Map<String, InsumoModel> porCodigo = new HashMap<>();
        Map<String, InsumoModel> porNombre = new HashMap<>();
        for (InsumoModel i : insumoRepository.findAll()) {
            porCodigo.putIfAbsent(clave(i.getCodigo()), i);
            if (i.getCodigoBarras() != null) porCodigo.putIfAbsent(clave(i.getCodigoBarras()), i);
            porNombre.putIfAbsent(clave(i.getNombre()), i);
        }
        Map<Long, Integer> vistosInsumo = new HashMap<>();
        Map<String, Integer> vistosNombre = new HashMap<>();

        List<Fila> filas = new ArrayList<>();
        int aplicados = 0;
        for (Renglon r : renglones) {
            Plan plan = planear(r, cat, permisos, porCodigo, porNombre, vistosInsumo, vistosNombre, ajustarExistencias);
            if (importar && plan.accion() != Accion.ERROR && plan.accion() != Accion.SIN_CAMBIOS) {
                if (aplicar(plan)) aplicados++;
            }
            filas.add(new Fila(r.numero(), plan.errores().isEmpty() ? plan.accion() : Accion.ERROR,
                    plan.insumoId(), plan.codigo(), plan.nombre(), plan.cambios(), plan.errores(), plan.avisos()));
        }
        return new Resultado(filas.size(), contar(filas, Accion.NUEVO), contar(filas, Accion.ACTUALIZA),
                contar(filas, Accion.SIN_CAMBIOS), contar(filas, Accion.ERROR), aplicados, importar, filas);
    }

    /** Valores tal como vienen en el archivo (texto sin espacios de más; null si la celda está vacía). */
    private record Renglon(int numero, String codigo, String nombre, String descripcion, String tipo, String unidad,
                           String almacen, String ubicacion, String fila, String columna,
                           Valor stock, Valor minimo, Valor costo) {}

    private record Valor(String escrito, Double numero) {
        boolean vacio() { return escrito == null; }
    }

    private List<Renglon> leer(MultipartFile archivo) {
        try (XSSFWorkbook libro = new XSSFWorkbook(archivo.getInputStream())) {
            DataFormatter formato = new DataFormatter(Locale.forLanguageTag("es-MX"));
            Sheet hoja = libro.getSheet(HOJA) != null ? libro.getSheet(HOJA) : libro.getSheetAt(0);
            Map<String, Integer> col = columnas(hoja.getRow(0), formato);
            if (!col.containsKey(clave(C_NOMBRE))) {
                throw new BadRequestException("No encontré la columna «" + C_NOMBRE + "» en la primera fila de la hoja «"
                        + hoja.getSheetName() + "». Descarga la plantilla de insumos y llénala.");
            }
            List<Renglon> renglones = new ArrayList<>();
            for (int n = 1; n <= hoja.getLastRowNum(); n++) {
                Row row = hoja.getRow(n);
                if (row == null) continue;
                Renglon r = new Renglon(n + 1,
                        texto(row, col, C_CODIGO, formato), texto(row, col, C_NOMBRE, formato),
                        texto(row, col, C_DESCRIPCION, formato), texto(row, col, C_TIPO, formato),
                        texto(row, col, C_UNIDAD, formato), texto(row, col, C_ALMACEN, formato),
                        texto(row, col, C_UBICACION, formato), texto(row, col, C_FILA, formato),
                        texto(row, col, C_COLUMNA, formato), valor(row, col, C_STOCK, formato),
                        valor(row, col, C_MINIMO, formato), valor(row, col, C_COSTO, formato));
                if (vacio(r)) continue;
                if (renglones.size() >= FILAS_MAXIMAS) {
                    throw new BadRequestException("La plantilla admite hasta " + FILAS_MAXIMAS + " insumos por carga");
                }
                renglones.add(r);
            }
            if (renglones.isEmpty()) throw new BadRequestException("La hoja «" + hoja.getSheetName() + "» no tiene insumos");
            return renglones;
        } catch (IOException | RuntimeException e) {
            if (e instanceof BadRequestException bad) throw bad;
            throw new BadRequestException("El archivo no es un Excel .xlsx válido");
        }
    }

    // ================================================================== qué hacer con cada renglón

    private record Plan(Accion accion, Long insumoId, String codigo, String nombre, InsumoCreateDTO crear,
                        InsumoUpdateDTO actualizar, Double ajusteStock, Double costo,
                        List<String> cambios, List<String> errores, List<String> avisos) {}

    private Plan planear(Renglon r, Catalogos cat, Permisos permisos, Map<String, InsumoModel> porCodigo,
                         Map<String, InsumoModel> porNombre, Map<Long, Integer> vistosInsumo,
                         Map<String, Integer> vistosNombre, boolean ajustarExistencias) {
        List<String> errores = new ArrayList<>();
        List<String> avisos = new ArrayList<>();
        List<String> cambios = new ArrayList<>();

        InsumoModel existente = null;
        if (r.codigo() != null) {
            existente = porCodigo.get(clave(r.codigo()));
            if (existente == null) {
                errores.add("No existe un insumo con el código " + r.codigo() + " (para uno nuevo deja el código vacío)");
            }
        }
        if (r.nombre() != null) {
            InsumoModel mismoNombre = porNombre.get(clave(r.nombre()));
            if (existente == null && r.codigo() == null && mismoNombre != null) {
                existente = mismoNombre;
                avisos.add("Ya existe un insumo con ese nombre: se modifica");
            } else if (existente != null && mismoNombre != null && !mismoNombre.getId().equals(existente.getId())) {
                errores.add("El nombre ya lo usa otro insumo (código " + codigoVisible(mismoNombre) + ")");
            }
            if (r.nombre().length() > 150) errores.add("El nombre no puede exceder 150 caracteres");
        }
        if (existente != null) {
            Integer otra = vistosInsumo.putIfAbsent(existente.getId(), r.numero());
            if (otra != null) errores.add("Insumo repetido: ya viene en la fila " + otra);
            if (existente.isConjunto()) errores.add("Es un complemento fabricado: edítalo en Complementos y conjuntos");
        } else if (r.nombre() != null) {
            Integer otra = vistosNombre.putIfAbsent(clave(r.nombre()), r.numero());
            if (otra != null) errores.add("Nombre repetido: ya viene en la fila " + otra);
        }
        if (existente == null && r.nombre() == null) errores.add("Falta el nombre");
        if (r.descripcion() != null && r.descripcion().length() > 500) errores.add("La descripción no puede exceder 500 caracteres");

        TipoInsumoModel tipo = r.tipo() == null ? null : buscarTipo(cat, r.tipo());
        if (r.tipo() != null && tipo == null) errores.add("Tipo de insumo inexistente o inactivo: " + r.tipo());
        UnidadMedidaModel unidad = r.unidad() == null ? null : buscarUnidad(cat, r.unidad());
        if (r.unidad() != null && unidad == null) errores.add("Unidad de medida inexistente o inactiva: " + r.unidad());
        if (existente == null && r.unidad() == null) errores.add("Falta la unidad de medida");
        AlmacenLista almacen = r.almacen() == null ? null : buscarAlmacen(cat, r.almacen());
        if (r.almacen() != null && almacen == null) errores.add("Almacén inexistente o inactivo: " + r.almacen());

        Double stock = numeroValido(r.stock(), "stock actual", errores);
        Double minimo = numeroValido(r.minimo(), "stock mínimo", errores);
        Double costo = numeroValido(r.costo(), "costo de cotización", errores);
        if (costo != null && costo <= 0) {
            errores.add("El costo de cotización debe ser mayor a 0");
            costo = null;
        }

        if (existente == null) {
            if (!permisos.crear()) errores.add("No tienes permiso para crear insumos");
            if (costo != null && !permisos.costos()) {
                avisos.add("El costo no se guarda: no tienes permiso de costos de insumos");
                costo = null;
            }
            InsumoCreateDTO dto = new InsumoCreateDTO();
            dto.setNombre(r.nombre());
            dto.setDescripcion(r.descripcion());
            dto.setTipoInsumo(tipo == null ? null : tipo.getCodigo());
            dto.setUnidadMedidaId(unidad == null ? null : unidad.getId());
            dto.setAlmacenId(almacen == null ? null : almacen.id());
            dto.setUbicacion(r.ubicacion());
            dto.setFila(r.fila());
            dto.setColumna(r.columna());
            dto.setStockActual(stock == null ? 0.0 : stock);
            dto.setStockMinimo(minimo == null ? 0.0 : minimo);
            cambios.add("Alta" + (stock != null && stock > 0 ? " con " + numero(stock) + " de existencia" : ""));
            if (costo != null) cambios.add("Costo: " + moneda(costo));
            return new Plan(errores.isEmpty() ? Accion.NUEVO : Accion.ERROR, null, null, r.nombre(), dto, null,
                    null, costo, cambios, errores, avisos);
        }

        // Insumo que ya existe: solo cambia lo que trae el archivo.
        InsumoUpdateDTO dto = new InsumoUpdateDTO();
        dto.setNombre(cambio(cambios, "Nombre", existente.getNombre(), r.nombre()));
        dto.setDescripcion(cambio(cambios, "Descripción", existente.getDescripcion(), r.descripcion()));
        String tipoActual = existente.getTipoInsumo();
        String tipoNuevo = tipo == null ? tipoActual : tipo.getCodigo();
        if (tipo != null && !clave(tipoNuevo).equals(clave(tipoActual))) {
            cambios.add("Tipo: " + nvl(nombreTipo(cat, tipoActual)) + " → " + tipo.getNombre());
        }
        dto.setTipoInsumo(tipoNuevo);
        Long unidadActual = existente.getUnidadMedida() == null ? null : existente.getUnidadMedida().getId();
        dto.setUnidadMedidaId(unidad == null ? unidadActual : Long.valueOf(unidad.getId()));
        if (unidad != null && !Objects.equals(unidad.getId(), unidadActual)) {
            cambios.add("Unidad: " + nvl(existente.getUnidadMedida() == null ? null : existente.getUnidadMedida().getNombre())
                    + " → " + unidad.getNombre());
        }
        Long almacenActual = existente.getAlmacen() == null ? null : existente.getAlmacen().getId();
        dto.setAlmacenId(almacen == null ? almacenActual : almacen.id());
        if (almacen != null && !Objects.equals(almacen.id(), almacenActual)) {
            cambios.add("Almacén: " + nvl(existente.getAlmacen() == null ? null : existente.getAlmacen().getNombre())
                    + " → " + almacen.nombre());
        }
        dto.setUbicacion(cambio(cambios, "Ubicación", existente.getUbicacion(), r.ubicacion()));
        dto.setFila(cambio(cambios, "Fila", existente.getFila(), r.fila()));
        dto.setColumna(cambio(cambios, "Columna", existente.getColumna(), r.columna()));
        dto.setStockMinimo(minimo == null ? existente.getStockMinimo() : minimo);
        if (minimo != null && !igual(minimo, existente.getStockMinimo())) {
            cambios.add("Stock mínimo: " + numero(existente.getStockMinimo()) + " → " + numero(minimo));
        }
        boolean cambiaDatos = !cambios.isEmpty();
        if (cambiaDatos && !permisos.editar()) errores.add("No tienes permiso para editar insumos");

        Double ajuste = null;
        if (stock != null && !igual(stock, existente.getStockActual())) {
            String texto = "Existencia: " + numero(existente.getStockActual()) + " → " + numero(stock);
            if (!ajustarExistencias) {
                avisos.add(texto + " no se ajusta: activa «Ajustar existencias»");
            } else if (!permisos.stock()) {
                avisos.add(texto + " no se ajusta: no tienes permiso de ajustes de stock");
            } else {
                ajuste = stock - (existente.getStockActual() == null ? 0.0 : existente.getStockActual());
                cambios.add(texto + " (ajuste de kardex)");
            }
        }
        Double costoNuevo = null;
        if (costo != null && !igual(costo, existente.getCostoCotizacion())) {
            if (!permisos.costos()) {
                avisos.add("El costo no se guarda: no tienes permiso de costos de insumos");
            } else {
                costoNuevo = costo;
                cambios.add("Costo: " + (existente.getCostoCotizacion() == null ? "sin costo" : moneda(existente.getCostoCotizacion()))
                        + " → " + moneda(costo));
            }
        }
        Accion accion = !errores.isEmpty() ? Accion.ERROR : cambios.isEmpty() ? Accion.SIN_CAMBIOS : Accion.ACTUALIZA;
        return new Plan(accion, existente.getId(), codigoVisible(existente), existente.getNombre(), null,
                cambiaDatos ? dto : null, ajuste, costoNuevo, cambios, errores, avisos);
    }

    /** Aplica un renglón; si algo falla lo anota en sus errores y sigue con los demás. */
    private boolean aplicar(Plan plan) {
        Long id = plan.insumoId();
        try {
            if (plan.crear() != null) {
                InsumoResponseDTO creado = insumoService.crear(plan.crear());
                id = creado.getId();
            }
            // La existencia se ajusta antes de guardar el mínimo nuevo: al revés, un mínimo que sube
            // con la existencia todavía vieja dispara un aviso de «stock mínimo alcanzado» que no es real.
            if (plan.ajusteStock() != null && Math.abs(plan.ajusteStock()) > TOLERANCIA) {
                insumoService.ajustarStock(id, Math.abs(plan.ajusteStock()),
                        plan.ajusteStock() > 0 ? "ENTRADA" : "SALIDA", MOTIVO_AJUSTE);
            }
            if (plan.crear() == null && plan.actualizar() != null) insumoService.actualizar(id, plan.actualizar());
            if (plan.costo() != null) insumoService.actualizarCostoCotizacion(id, plan.costo());
            return true;
        } catch (RuntimeException e) {
            String motivo = e.getMessage() == null ? "No se pudo guardar" : e.getMessage();
            plan.errores().add(plan.crear() != null && id != null ? "Se creó, pero no se completó: " + motivo : motivo);
            return false;
        }
    }

    // ================================================================== catálogos y permisos

    private record AlmacenLista(Long id, String nombre) {}

    private record Catalogos(List<TipoInsumoModel> tipos, List<UnidadMedidaModel> unidades,
                             List<AlmacenLista> almacenes) {}

    private Catalogos catalogos() {
        List<UnidadMedidaModel> unidades = unidadMedidaRepository.findByEstado(true).stream()
                .sorted(Comparator.comparing(UnidadMedidaModel::getNombre, String.CASE_INSENSITIVE_ORDER)).toList();
        return new Catalogos(tipoInsumoRepository.findByActivoTrueOrderByNombreAsc(), unidades,
                almacenService.listar(true).stream().map(a -> new AlmacenLista(a.getId(), a.getNombre())).toList());
    }

    private record Permisos(boolean crear, boolean editar, boolean stock, boolean costos) {}

    private Permisos permisos() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return new Permisos(false, false, false, false);
        List<String> autoridades = auth.getAuthorities().stream().map(a -> a.getAuthority()).toList();
        return new Permisos(autoridades.contains(P_CREAR), autoridades.contains(P_EDITAR),
                autoridades.contains(P_STOCK), autoridades.contains(P_COSTOS));
    }

    /** El código que se ve en la lista de Insumos: el de barras, o el interno si no tiene. */
    private static String codigoVisible(InsumoModel i) {
        String barras = i.getCodigoBarras();
        return barras != null && !barras.isBlank() ? barras : i.getCodigo();
    }

    private static TipoInsumoModel buscarTipo(Catalogos cat, String texto) {
        String c = clave(texto);
        return cat.tipos().stream()
                .filter(t -> clave(t.getNombre()).equals(c) || clave(t.getCodigo()).equals(c))
                .findFirst().orElse(null);
    }

    private static String nombreTipo(Catalogos cat, String codigo) {
        if (codigo == null) return null;
        TipoInsumoModel tipo = buscarTipo(cat, codigo);
        return tipo == null ? codigo : tipo.getNombre();
    }

    private static UnidadMedidaModel buscarUnidad(Catalogos cat, String texto) {
        String c = clave(texto);
        return cat.unidades().stream().filter(u -> clave(u.getNombre()).equals(c)).findFirst()
                .orElseGet(() -> {
                    List<UnidadMedidaModel> porSimbolo = cat.unidades().stream()
                            .filter(u -> clave(u.getSimbolo()).equals(c)).toList();
                    return porSimbolo.size() == 1 ? porSimbolo.get(0) : null;
                });
    }

    private static AlmacenLista buscarAlmacen(Catalogos cat, String texto) {
        String c = clave(texto);
        return cat.almacenes().stream().filter(a -> clave(a.nombre()).equals(c)).findFirst().orElse(null);
    }

    // ================================================================== celdas

    private static Map<String, Integer> columnas(Row encabezado, DataFormatter formato) {
        Map<String, Integer> columnas = new HashMap<>();
        if (encabezado == null) return columnas;
        for (Cell cell : encabezado) {
            String valor = clave(formato.formatCellValue(cell));
            if (!valor.isEmpty()) {
                columnas.putIfAbsent(valor, cell.getColumnIndex());
                // También sin el asterisco, por si alguien lo borra.
                columnas.putIfAbsent(valor.replace("*", "").trim(), cell.getColumnIndex());
            }
        }
        for (String nombre : COLUMNAS) {
            Integer sinAsterisco = columnas.get(clave(nombre).replace("*", "").trim());
            if (sinAsterisco != null) columnas.putIfAbsent(clave(nombre), sinAsterisco);
        }
        return columnas;
    }

    private static String texto(Row row, Map<String, Integer> col, String nombre, DataFormatter formato) {
        Integer i = col.get(clave(nombre));
        if (i == null) return null;
        Cell cell = row.getCell(i);
        if (cell == null) return null;
        String valor;
        if (cell.getCellType() == CellType.FORMULA) {
            valor = switch (cell.getCachedFormulaResultType()) {
                case STRING -> cell.getStringCellValue();
                case NUMERIC -> formato.formatRawCellContents(cell.getNumericCellValue(),
                        cell.getCellStyle().getDataFormat(), cell.getCellStyle().getDataFormatString());
                default -> "";
            };
        } else if (cell.getCellType() == CellType.NUMERIC && !DateUtil.isCellDateFormatted(cell)) {
            // Códigos de barras y filas numéricas: sin separadores de miles ni notación científica.
            valor = java.math.BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
        } else {
            valor = formato.formatCellValue(cell);
        }
        valor = valor == null ? "" : valor.replace(' ', ' ').trim().replaceAll("\\s+", " ");
        return valor.isEmpty() ? null : valor;
    }

    private static Valor valor(Row row, Map<String, Integer> col, String nombre, DataFormatter formato) {
        String escrito = texto(row, col, nombre, formato);
        if (escrito == null) return new Valor(null, null);
        Cell cell = row.getCell(col.get(clave(nombre)));
        CellType tipo = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        if (tipo == CellType.NUMERIC) return new Valor(escrito, cell.getNumericCellValue());
        return new Valor(escrito, numeroDeTexto(escrito));
    }

    private static Double numeroValido(Valor v, String campo, List<String> errores) {
        if (v.vacio()) return null;
        if (v.numero() == null || !Double.isFinite(v.numero())) {
            errores.add("El " + campo + " no es un número: " + v.escrito());
            return null;
        }
        if (v.numero() < 0) {
            errores.add("El " + campo + " no puede ser negativo");
            return null;
        }
        return v.numero();
    }

    private static Double numeroDeTexto(String texto) {
        String limpio = texto.replace("$", "").replace(" ", "").trim();
        limpio = limpio.contains(".") && limpio.contains(",") ? limpio.replace(",", "") : limpio.replace(",", ".");
        try {
            return Double.parseDouble(limpio);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean vacio(Renglon r) {
        return r.codigo() == null && r.nombre() == null && r.descripcion() == null && r.tipo() == null
                && r.unidad() == null && r.almacen() == null && r.ubicacion() == null && r.fila() == null
                && r.columna() == null && r.stock().vacio() && r.minimo().vacio() && r.costo().vacio();
    }

    // ================================================================== apoyo

    private static void validarArchivo(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty() || archivo.getOriginalFilename() == null
                || !archivo.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".xlsx")
                || archivo.getSize() > TAMANO_MAXIMO) {
            throw new BadRequestException("Selecciona un archivo .xlsx de hasta 5 MB");
        }
    }

    /** Devuelve el valor nuevo si el archivo trae uno distinto (y anota el cambio); si no, deja el actual. */
    private static String cambio(List<String> cambios, String campo, String actual, String nuevo) {
        if (nuevo == null) return actual;
        if (!nuevo.equals(actual == null ? null : actual.trim())) cambios.add(campo + ": " + nvl(actual) + " → " + nuevo);
        return nuevo;
    }

    private static boolean igual(Double a, Double b) {
        return Math.abs((a == null ? 0.0 : a) - (b == null ? 0.0 : b)) < TOLERANCIA;
    }

    private static String numero(Double v) {
        return java.math.BigDecimal.valueOf(v == null ? 0.0 : v).stripTrailingZeros().toPlainString();
    }

    private static String moneda(Double v) {
        return String.format(Locale.forLanguageTag("es-MX"), "$%,.4f", v).replaceAll("0{1,2}$", "");
    }

    private static String nvl(String v) {
        return v == null || v.isBlank() ? "(vacío)" : v;
    }

    private static int contar(List<Fila> filas, Accion accion) {
        return (int) filas.stream().filter(f -> f.accion() == accion).count();
    }

    static String clave(String valor) {
        if (valor == null) return "";
        String sinAcentos = Normalizer.normalize(valor, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return sinAcentos.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    private static void texto(Row row, int columna, String valor, XSSFCellStyle estilo) {
        Cell cell = row.createCell(columna);
        if (valor != null) cell.setCellValue(valor);
        cell.setCellStyle(estilo);
    }

    private static void numero(Row row, int columna, Double valor, XSSFCellStyle estilo) {
        Cell cell = row.createCell(columna);
        if (valor != null) cell.setCellValue(valor);
        cell.setCellStyle(estilo);
    }

    /** Estilos de la plantilla (Arial; encabezado azul marino; captura con borde gris). */
    private static final class Estilos {
        final XSSFCellStyle encabezado;
        final XSSFCellStyle encabezadoGris;
        final XSSFCellStyle texto;
        final XSSFCellStyle cantidad;
        final XSSFCellStyle moneda;
        final XSSFCellStyle titulo;
        final XSSFCellStyle seccion;
        final XSSFCellStyle negrita;
        final XSSFCellStyle ajustado;

        Estilos(XSSFWorkbook libro) {
            encabezado = base(libro, true, new byte[]{0x1F, 0x38, 0x64}, true, 10);
            encabezadoGris = base(libro, true, new byte[]{0x44, 0x54, 0x6A}, true, 10);
            texto = base(libro, false, null, false, 10);
            borde(texto);
            cantidad = base(libro, false, null, false, 10);
            borde(cantidad);
            cantidad.setDataFormat(libro.createDataFormat().getFormat("#,##0.####"));
            moneda = base(libro, false, null, false, 10);
            borde(moneda);
            moneda.setDataFormat(libro.createDataFormat().getFormat("\"$\"#,##0.00##"));
            titulo = base(libro, false, null, false, 16);
            titulo.getFont().setBold(true);
            titulo.getFont().setColor(new XSSFColor(new byte[]{0x1F, 0x38, 0x64}, null));
            seccion = base(libro, false, new byte[]{(byte) 0xD9, (byte) 0xE1, (byte) 0xF2}, false, 11);
            seccion.getFont().setBold(true);
            seccion.getFont().setColor(new XSSFColor(new byte[]{0x1F, 0x38, 0x64}, null));
            negrita = base(libro, false, null, false, 10);
            negrita.getFont().setBold(true);
            negrita.setVerticalAlignment(VerticalAlignment.TOP);
            ajustado = base(libro, false, null, false, 10);
            ajustado.setWrapText(true);
            ajustado.setVerticalAlignment(VerticalAlignment.TOP);
        }

        private static XSSFCellStyle base(XSSFWorkbook libro, boolean blanco, byte[] relleno, boolean centrado, int tamano) {
            XSSFCellStyle s = libro.createCellStyle();
            XSSFFont f = libro.createFont();
            f.setFontName("Arial");
            f.setFontHeightInPoints((short) tamano);
            if (blanco) {
                f.setBold(true);
                f.setColor(new XSSFColor(new byte[]{(byte) 0xFF, (byte) 0xFF, (byte) 0xFF}, null));
            }
            s.setFont(f);
            if (relleno != null) {
                s.setFillForegroundColor(new XSSFColor(relleno, null));
                s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            }
            if (centrado) {
                s.setAlignment(HorizontalAlignment.CENTER);
                s.setWrapText(true);
                borde(s);
            }
            s.setVerticalAlignment(VerticalAlignment.CENTER);
            return s;
        }

        private static void borde(XSSFCellStyle s) {
            s.setBorderTop(BorderStyle.THIN);
            s.setBorderBottom(BorderStyle.THIN);
            s.setBorderLeft(BorderStyle.THIN);
            s.setBorderRight(BorderStyle.THIN);
            XSSFColor gris = new XSSFColor(new byte[]{(byte) 0xBF, (byte) 0xBF, (byte) 0xBF}, null);
            s.setTopBorderColor(gris);
            s.setBottomBorderColor(gris);
            s.setLeftBorderColor(gris);
            s.setRightBorderColor(gris);
        }
    }
}
