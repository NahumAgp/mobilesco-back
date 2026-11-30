package com.mobilesco.mobilesco_back.modules.cfdi.application.usecases;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.EstadosCfdi;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiConceptoModel;
import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.InsumoProveedorEquivalenciaModel;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.out.persistence.repositories.InsumoProveedorEquivalenciaRepository;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.DetalleCompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;

import lombok.RequiredArgsConstructor;

/**
 * Reconoce a qué insumo interno corresponde un concepto del CFDI, en este orden:
 * 1) equivalencia activa del proveedor (se confirma automáticamente);
 * 2) partidas de la orden de compra indicada (sólo sugerencia);
 * 3) similitud de descripción o código contra el catálogo (sólo sugerencia).
 * Si nada coincide, el concepto queda PENDIENTE para revisión humana. Nunca crea insumos.
 */
@Service
@RequiredArgsConstructor
public class MotorEquivalenciasService {

    static final double UMBRAL_ORDEN = 0.20;
    static final double UMBRAL_CATALOGO = 0.34;
    private static final int MAX_TERMINOS = 3;
    private static final int MAX_CANDIDATOS_POR_TERMINO = 40;
    public static final String USUARIO_SISTEMA = "sistema";

    private final InsumoProveedorEquivalenciaRepository equivalenciaRepository;
    private final InsumoRepository insumoRepository;
    private final DetalleCompraRepository detalleCompraRepository;

    /** Recalcula la sugerencia de un concepto sin tocar decisiones humanas ya tomadas. */
    public void sugerir(FacturaCfdiConceptoModel concepto, Long proveedorId, List<DetalleCompraModel> detallesOrden) {
        if (concepto.resuelto()) {
            return;
        }
        concepto.limpiarAsignacion();
        concepto.setEstadoConciliacion(EstadosCfdi.CONCEPTO_PENDIENTE);

        if (proveedorId != null && porEquivalencia(concepto, proveedorId)) {
            return;
        }
        Set<String> tokens = TextoConcepto.tokens(concepto.getDescripcion());
        if (detallesOrden != null && !detallesOrden.isEmpty() && porOrden(concepto, tokens, detallesOrden)) {
            return;
        }
        porCatalogo(concepto, tokens);
    }

    private boolean porEquivalencia(FacturaCfdiConceptoModel concepto, Long proveedorId) {
        var equivalencia = equivalenciaRepository.findByClaveActiva(
                InsumoProveedorEquivalenciaModel.claveActiva(proveedorId, concepto.getClaveBusqueda()));
        if (equivalencia.isEmpty()) {
            return false;
        }
        InsumoProveedorEquivalenciaModel eq = equivalencia.get();
        InsumoModel insumo = eq.getInsumo();
        if (!Boolean.TRUE.equals(insumo.getActivo()) || insumo.isConjunto()) {
            // La equivalencia apunta a un insumo dado de baja: se pide revisión humana.
            return false;
        }
        asignar(concepto, insumo, eq.getUnidadCompra(), eq.getFactorConversion(), EstadosCfdi.ORIGEN_EQUIVALENCIA, 1.0);
        concepto.setEquivalencia(eq);
        concepto.setEstadoConciliacion(EstadosCfdi.CONCEPTO_CONFIRMADO);
        concepto.setConciliadoPor(USUARIO_SISTEMA);
        concepto.setFechaConciliacion(LocalDateTime.now());
        return true;
    }

    private boolean porOrden(FacturaCfdiConceptoModel concepto, Set<String> tokens, List<DetalleCompraModel> detallesOrden) {
        DetalleCompraModel mejor = null;
        double mejorPuntaje = 0;
        for (DetalleCompraModel detalle : detallesOrden) {
            double puntaje = puntaje(concepto, tokens, detalle.getInsumo());
            if (puntaje > mejorPuntaje) {
                mejorPuntaje = puntaje;
                mejor = detalle;
            }
        }
        if (mejor == null || mejorPuntaje < UMBRAL_ORDEN) {
            return false;
        }
        asignar(concepto, mejor.getInsumo(), mejor.getUnidadCompra(), BigDecimal.valueOf(mejor.getFactorConversion()),
                EstadosCfdi.ORIGEN_ORDEN_COMPRA, mejorPuntaje);
        concepto.setEstadoConciliacion(EstadosCfdi.CONCEPTO_SUGERIDO);
        return true;
    }

    private void porCatalogo(FacturaCfdiConceptoModel concepto, Set<String> tokens) {
        Map<Long, InsumoModel> candidatos = new LinkedHashMap<>();
        if (concepto.getNoIdentificacion() != null) {
            insumoRepository.buscarPorTermino(concepto.getNoIdentificacion().trim(), true).stream()
                    .limit(MAX_CANDIDATOS_POR_TERMINO)
                    .forEach(insumo -> candidatos.putIfAbsent(insumo.getId(), insumo));
        }
        tokens.stream()
                .filter(token -> token.length() >= 3)
                .sorted(Comparator.comparingInt(String::length).reversed())
                .limit(MAX_TERMINOS)
                .forEach(token -> insumoRepository.buscarPorTermino(token, true).stream()
                        .limit(MAX_CANDIDATOS_POR_TERMINO)
                        .forEach(insumo -> candidatos.putIfAbsent(insumo.getId(), insumo)));

        InsumoModel mejor = null;
        double mejorPuntaje = 0;
        for (InsumoModel insumo : candidatos.values()) {
            if (insumo.isConjunto() || !Boolean.TRUE.equals(insumo.getActivo())) continue;
            double puntaje = puntaje(concepto, tokens, insumo);
            if (puntaje > mejorPuntaje) {
                mejorPuntaje = puntaje;
                mejor = insumo;
            }
        }
        if (mejor == null || mejorPuntaje < UMBRAL_CATALOGO) {
            return;
        }
        // Presentación sugerida: la de la última compra del insumo; si no hay, su unidad de consumo.
        UnidadMedidaModel unidad = mejor.getUnidadMedida();
        BigDecimal factor = BigDecimal.ONE;
        List<DetalleCompraModel> ultima = detalleCompraRepository.findPrecioAnteriorPorInsumo(mejor.getId(), PageRequest.of(0, 1));
        if (!ultima.isEmpty() && ultima.get(0).getFactorConversion() != null && ultima.get(0).getFactorConversion() > 0) {
            unidad = ultima.get(0).getUnidadCompra();
            factor = BigDecimal.valueOf(ultima.get(0).getFactorConversion());
        }
        asignar(concepto, mejor, unidad, factor, EstadosCfdi.ORIGEN_DESCRIPCION, mejorPuntaje);
        concepto.setEstadoConciliacion(EstadosCfdi.CONCEPTO_SUGERIDO);
    }

    static double puntaje(FacturaCfdiConceptoModel concepto, Set<String> tokens, InsumoModel insumo) {
        String codigoProveedor = concepto.getNoIdentificacion();
        if (codigoProveedor != null && !codigoProveedor.isBlank()) {
            String codigo = codigoProveedor.trim();
            if (codigo.equalsIgnoreCase(insumo.getCodigo()) || codigo.equalsIgnoreCase(insumo.getCodigoBarras())) {
                return 0.95;
            }
        }
        return TextoConcepto.similitud(tokens, TextoConcepto.tokens(insumo.getNombre() + " " + insumo.getCodigo()));
    }

    private static void asignar(FacturaCfdiConceptoModel concepto, InsumoModel insumo, UnidadMedidaModel unidad,
            BigDecimal factor, String origen, double puntaje) {
        concepto.setInsumo(insumo);
        concepto.setUnidadCompra(unidad);
        concepto.setFactorConversion(factor);
        concepto.setOrigenSugerencia(origen);
        concepto.setPuntajeSugerencia(BigDecimal.valueOf(Math.min(puntaje, 1.0)).setScale(4, RoundingMode.HALF_UP));
    }
}
