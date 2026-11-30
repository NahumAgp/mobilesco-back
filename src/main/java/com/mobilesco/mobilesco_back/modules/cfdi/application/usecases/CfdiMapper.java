package com.mobilesco.mobilesco_back.modules.cfdi.application.usecases;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiConceptoModel;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiEventoModel;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiModel;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.InsumoProveedorEquivalenciaModel;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.in.api.dtos.CfdiDtos;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;

final class CfdiMapper {

    private CfdiMapper() {}

    static String nombreProveedor(ProveedorModel proveedor) {
        if (proveedor == null) return null;
        if (proveedor.getRazonSocial() != null && !proveedor.getRazonSocial().isBlank()) {
            return proveedor.getRazonSocial().trim();
        }
        return Stream.of(proveedor.getNombre(), proveedor.getApellidoPaterno(), proveedor.getApellidoMaterno())
                .filter(valor -> valor != null && !valor.isBlank())
                .map(String::trim)
                .collect(Collectors.joining(" "));
    }

    static CfdiDtos.CompraVinculada compra(CompraModel compra) {
        if (compra == null) return null;
        return new CfdiDtos.CompraVinculada(compra.getId(), compra.getFolio(), compra.getEstado(),
                compra.getFechaCompra(), compra.getTotal());
    }

    static CfdiDtos.FacturaResumen resumen(FacturaCfdiModel f) {
        return new CfdiDtos.FacturaResumen(
                f.getId(), f.getUuid(), f.getSerie(), f.getFolio(), f.getFechaEmision(),
                f.getEmisorRfc(), f.getEmisorNombre(),
                f.getProveedor() == null ? null : f.getProveedor().getId(),
                nombreProveedor(f.getProveedor()),
                f.getTotal(), f.getMoneda(), f.getEstado(), f.getEstadoSat(),
                compra(f.getCompra()),
                f.getFechaImportacion(), f.getImportadoPor());
    }

    static CfdiDtos.FacturaDetalle detalle(FacturaCfdiModel f, List<FacturaCfdiConceptoModel> conceptos,
            List<FacturaCfdiEventoModel> eventos, List<CompraModel> ordenesAbiertas) {
        return new CfdiDtos.FacturaDetalle(
                resumen(f),
                f.getReceptorRfc(), f.getReceptorNombre(), f.getReceptorUsoCfdi(), f.getTipoComprobante(),
                f.getFormaPago(), f.getMetodoPago(), f.getTipoCambio(), f.getSubtotal(), f.getDescuento(),
                f.getTotalImpuestosTrasladados(), f.getTotalImpuestosRetenidos(), f.getFechaTimbrado(),
                f.getFechaEstadoSat(), f.getNombreArchivo(),
                conceptos.stream().map(CfdiMapper::concepto).toList(),
                eventos.stream().map(e -> new CfdiDtos.Evento(e.getId(), e.getTipo(), e.getDetalle(), e.getUsuario(), e.getFecha())).toList(),
                ordenesAbiertas.stream().map(CfdiMapper::compra).toList());
    }

    static CfdiDtos.Concepto concepto(FacturaCfdiConceptoModel c) {
        BigDecimal cantidadConsumo = c.getFactorConversion() == null ? null
                : c.getCantidad().multiply(c.getFactorConversion()).setScale(6, RoundingMode.HALF_UP).stripTrailingZeros();
        var insumo = c.getInsumo();
        return new CfdiDtos.Concepto(
                c.getId(), c.getNumeroLinea(), c.getClaveProdServ(), c.getNoIdentificacion(), c.getCantidad(),
                c.getClaveUnidad(), c.getUnidad(), c.getDescripcion(), c.getValorUnitario(), c.getImporte(),
                c.getDescuento(), c.getImpuestosTrasladados(), c.getEstadoConciliacion(), c.getOrigenSugerencia(),
                c.getPuntajeSugerencia(),
                insumo == null ? null : insumo.getId(),
                insumo == null ? null : insumo.getCodigo(),
                insumo == null ? null : insumo.getNombre(),
                insumo == null || insumo.getUnidadMedida() == null ? null : insumo.getUnidadMedida().getSimbolo(),
                c.getUnidadCompra() == null ? null : c.getUnidadCompra().getId(),
                c.getUnidadCompra() == null ? null : c.getUnidadCompra().getSimbolo(),
                c.getFactorConversion(),
                cantidadConsumo,
                c.getEquivalencia() == null ? null : c.getEquivalencia().getId(),
                c.getDetalleCompra() == null ? null : c.getDetalleCompra().getId(),
                c.getConciliadoPor(), c.getFechaConciliacion());
    }

    static CfdiDtos.Equivalencia equivalencia(InsumoProveedorEquivalenciaModel e) {
        return new CfdiDtos.Equivalencia(
                e.getId(),
                e.getProveedor().getId(), nombreProveedor(e.getProveedor()),
                e.getInsumo().getId(), e.getInsumo().getCodigo(), e.getInsumo().getNombre(),
                e.getUnidadCompra().getId(), e.getUnidadCompra().getSimbolo(),
                e.getFactorConversion(), e.getCodigoExterno(), e.getClaveProdServ(), e.getClaveUnidad(),
                e.getDescripcionExterna(), e.getEstado(), e.getAprobadoPor(), e.getFechaAprobacion(),
                e.getDesactivadoPor(), e.getFechaDesactivacion(),
                e.getReemplazadaPor() == null ? null : e.getReemplazadaPor().getId());
    }
}
