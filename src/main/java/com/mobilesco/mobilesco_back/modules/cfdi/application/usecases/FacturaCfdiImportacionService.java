package com.mobilesco.mobilesco_back.modules.cfdi.application.usecases;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.cfdi.application.parser.CfdiDocumento;
import com.mobilesco.mobilesco_back.modules.cfdi.application.parser.CfdiXmlParser;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.EstadosCfdi;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiConceptoModel;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiModel;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.in.api.dtos.CfdiDtos;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.out.persistence.repositories.FacturaCfdiRepository;
import com.mobilesco.mobilesco_back.modules.configuracion.infrastructure.out.persistence.repositories.ConfiguracionSistemaRepository;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;
import com.mobilesco.mobilesco_back.modules.proveedor.infrastructure.out.persistence.repositories.ProveedorRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Importa un CFDI: valida, guarda el XML original y sus conceptos, identifica al proveedor y
 * calcula sugerencias. No crea compras, proveedores ni insumos, ni mueve inventario.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FacturaCfdiImportacionService {

    public static final String TIPO_INGRESO = "I";

    private final CfdiXmlParser parser;
    private final FacturaCfdiRepository facturaRepository;
    private final ProveedorRepository proveedorRepository;
    private final ConfiguracionSistemaRepository configuracionRepository;
    private final MotorEquivalenciasService motor;
    private final CfdiAuditoria auditoria;

    @Transactional
    public CfdiDtos.ResultadoImportacion importar(byte[] contenido, String nombreArchivo) {
        String nombre = validarNombre(nombreArchivo);
        CfdiDocumento cfdi = parser.parse(contenido);
        if (!TIPO_INGRESO.equals(cfdi.tipoComprobante())) {
            throw new ValidationException("Sólo se importan CFDI de ingreso (tipo I); el archivo es tipo "
                    + cfdi.tipoComprobante());
        }
        validarReceptor(cfdi.receptorRfc());

        String hash = TextoConcepto.sha256(contenido);
        var existente = facturaRepository.findByUuid(cfdi.uuid());
        if (existente.isPresent()) {
            FacturaCfdiModel factura = existente.get();
            if (!factura.getXmlSha256().equals(hash)) {
                throw new ValidationException("El UUID " + cfdi.uuid()
                        + " ya fue importado con un contenido distinto; revisa el origen del archivo");
            }
            auditoria.registrar(factura.getId(), EstadosCfdi.EVENTO_REIMPORTACION,
                    "Se volvió a cargar el archivo " + nombre + "; no se duplicó la factura");
            return resultado(factura, nombre, true, "La factura ya estaba importada", List.of());
        }

        List<String> advertencias = new ArrayList<>(cfdi.advertencias());
        ProveedorModel proveedor = buscarProveedor(cfdi.emisorRfc(), advertencias);

        FacturaCfdiModel factura = nuevaFactura(cfdi, contenido, hash, nombre, proveedor);
        for (CfdiDocumento.Concepto c : cfdi.conceptos()) {
            factura.getConceptos().add(nuevoConcepto(factura, c));
        }
        if (proveedor != null) {
            factura.getConceptos().forEach(concepto -> motor.sugerir(concepto, proveedor.getId(), null));
        }
        factura.setEstado(estadoProceso(factura));
        factura = facturaRepository.saveAndFlush(factura);

        auditoria.registrar(factura.getId(), EstadosCfdi.EVENTO_IMPORTADA,
                "Archivo " + nombre + " con " + factura.getConceptos().size() + " conceptos");
        for (String advertencia : advertencias) {
            auditoria.registrar(factura.getId(), EstadosCfdi.EVENTO_ADVERTENCIA, advertencia);
        }
        log.info("CFDI {} importado como factura {}", factura.getUuid(), factura.getId());
        return resultado(factura, nombre, false, "Factura importada", advertencias);
    }

    static String estadoProceso(FacturaCfdiModel factura) {
        if (factura.cerrada()) return factura.getEstado();
        if (factura.getProveedor() == null) return EstadosCfdi.FACTURA_PENDIENTE_PROVEEDOR;
        boolean resueltos = factura.getConceptos().stream().allMatch(FacturaCfdiConceptoModel::resuelto);
        return resueltos ? EstadosCfdi.FACTURA_CONCILIADA : EstadosCfdi.FACTURA_PENDIENTE_CONCILIACION;
    }

    private void validarReceptor(String receptorRfc) {
        String rfcEmpresa = configuracionRepository.findAll().stream()
                .map(config -> config.getRfc())
                .filter(rfc -> rfc != null && !rfc.isBlank())
                .map(rfc -> rfc.trim().toUpperCase(Locale.ROOT))
                .findFirst()
                .orElse(null);
        if (rfcEmpresa != null && !rfcEmpresa.equals(receptorRfc)) {
            throw new ValidationException("La factura está emitida al RFC " + receptorRfc
                    + " y no al de la empresa (" + rfcEmpresa + ")");
        }
    }

    private ProveedorModel buscarProveedor(String rfc, List<String> advertencias) {
        try {
            var proveedor = proveedorRepository.findByRfcIgnoreCase(rfc);
            if (proveedor.isEmpty()) {
                advertencias.add("No hay un proveedor registrado con RFC " + rfc + "; asígnalo o dalo de alta");
                return null;
            }
            if (!Boolean.TRUE.equals(proveedor.get().getActivo())) {
                advertencias.add("El proveedor con RFC " + rfc + " está inactivo; asigna un proveedor activo");
                return null;
            }
            return proveedor.get();
        } catch (IncorrectResultSizeDataAccessException e) {
            advertencias.add("Hay varios proveedores con RFC " + rfc + "; selecciona el correcto");
            return null;
        }
    }

    private FacturaCfdiModel nuevaFactura(CfdiDocumento cfdi, byte[] contenido, String hash, String nombre,
            ProveedorModel proveedor) {
        FacturaCfdiModel factura = new FacturaCfdiModel();
        factura.setUuid(cfdi.uuid());
        factura.setVersionCfdi(cfdi.version());
        factura.setSerie(cfdi.serie());
        factura.setFolio(cfdi.folio());
        factura.setFechaEmision(cfdi.fecha());
        factura.setFechaTimbrado(cfdi.fechaTimbrado());
        factura.setTipoComprobante(cfdi.tipoComprobante());
        factura.setEmisorRfc(cfdi.emisorRfc());
        factura.setEmisorNombre(cfdi.emisorNombre());
        factura.setEmisorRegimen(cfdi.emisorRegimen());
        factura.setReceptorRfc(cfdi.receptorRfc());
        factura.setReceptorNombre(cfdi.receptorNombre());
        factura.setReceptorUsoCfdi(cfdi.receptorUsoCfdi());
        factura.setMoneda(cfdi.moneda());
        factura.setTipoCambio(cfdi.tipoCambio());
        factura.setFormaPago(cfdi.formaPago());
        factura.setMetodoPago(cfdi.metodoPago());
        factura.setSubtotal(cfdi.subtotal());
        factura.setDescuento(cfdi.descuento());
        factura.setTotalImpuestosTrasladados(cfdi.totalImpuestosTrasladados());
        factura.setTotalImpuestosRetenidos(cfdi.totalImpuestosRetenidos());
        factura.setTotal(cfdi.total());
        factura.setProveedor(proveedor);
        factura.setEstadoSat(EstadosCfdi.SAT_NO_VERIFICADO);
        factura.setXmlContenido(contenido);
        factura.setXmlSha256(hash);
        factura.setNombreArchivo(nombre);
        factura.setImportadoPor(auditoria.usuarioActual());
        return factura;
    }

    private FacturaCfdiConceptoModel nuevoConcepto(FacturaCfdiModel factura, CfdiDocumento.Concepto c) {
        FacturaCfdiConceptoModel concepto = new FacturaCfdiConceptoModel();
        concepto.setFactura(factura);
        concepto.setNumeroLinea(c.numeroLinea());
        concepto.setClaveProdServ(c.claveProdServ());
        concepto.setNoIdentificacion(c.noIdentificacion());
        concepto.setCantidad(c.cantidad());
        concepto.setClaveUnidad(c.claveUnidad());
        concepto.setUnidad(c.unidad());
        concepto.setDescripcion(c.descripcion());
        concepto.setValorUnitario(c.valorUnitario());
        concepto.setImporte(c.importe());
        concepto.setDescuento(c.descuento());
        concepto.setImpuestosTrasladados(c.impuestosTrasladados());
        concepto.setImpuestosRetenidos(c.impuestosRetenidos());
        concepto.setClaveBusqueda(TextoConcepto.claveBusqueda(
                c.noIdentificacion(), c.claveProdServ(), c.descripcion(), c.claveUnidad()));
        concepto.setEstadoConciliacion(EstadosCfdi.CONCEPTO_PENDIENTE);
        return concepto;
    }

    private static String validarNombre(String nombreArchivo) {
        String nombre = nombreArchivo == null ? "" : nombreArchivo.trim();
        if (nombre.isEmpty() || nombre.length() > 128 || nombre.contains("/") || nombre.contains("\\")
                || nombre.chars().anyMatch(Character::isISOControl)) {
            throw new ValidationException("El nombre del archivo no es válido");
        }
        if (!nombre.toLowerCase(Locale.ROOT).endsWith(".xml")) {
            throw new ValidationException("Sólo se aceptan archivos .xml");
        }
        return nombre;
    }

    private static CfdiDtos.ResultadoImportacion resultado(FacturaCfdiModel factura, String nombre, boolean duplicada,
            String mensaje, List<String> advertencias) {
        int conciliados = (int) factura.getConceptos().stream().filter(FacturaCfdiConceptoModel::resuelto).count();
        return new CfdiDtos.ResultadoImportacion(nombre, true, duplicada, factura.getId(), factura.getUuid(),
                factura.getEmisorRfc(), factura.getEmisorNombre(), factura.getTotal(), factura.getEstado(),
                factura.getConceptos().size(), conciliados, mensaje, List.copyOf(advertencias));
    }
}
