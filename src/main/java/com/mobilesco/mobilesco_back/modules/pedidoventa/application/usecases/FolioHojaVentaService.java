package com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases;

import java.math.BigInteger;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.FolioHojaVentaModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.TipoHojaVenta;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.FolioHoja;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.FoliosHoja;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.NuevoFolioHoja;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.FolioHojaVentaRepository;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.PedidoVentaRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;

/**
 * Empalme de folios: los formatos de papel ya vienen foliados de imprenta, así que al imprimir
 * se registra en qué hoja salió cada documento de la venta.
 */
@Service @RequiredArgsConstructor
public class FolioHojaVentaService {
    private static final Map<TipoHojaVenta, String> NOMBRES = Map.of(
            TipoHojaVenta.PEDIDO, "pedido",
            TipoHojaVenta.ORDEN_PRODUCCION, "orden de producción",
            TipoHojaVenta.RECIBO_ENTREGA, "recibo de entrega");

    private final PedidoVentaRepository pedidoRepository;
    private final FolioHojaVentaRepository folioRepository;

    @Transactional(readOnly = true)
    public FoliosHoja listar(Long pedidoId) {
        if (!pedidoRepository.existsById(pedidoId)) throw noEncontrada();
        var registros = folioRepository.findByPedidoIdOrderByFechaRegistroDesc(pedidoId).stream().map(this::mapear).toList();
        Map<TipoHojaVenta, String> siguientes = new EnumMap<>(TipoHojaVenta.class);
        for (TipoHojaVenta tipo : TipoHojaVenta.values()) {
            String siguiente = siguiente(folioRepository.folios(tipo));
            if (siguiente != null) siguientes.put(tipo, siguiente);
        }
        return new FoliosHoja(registros, siguientes);
    }

    /** Registra la hoja usada; volver a imprimir en la misma hoja no duplica el registro. */
    @Transactional
    public FolioHoja registrar(Long pedidoId, NuevoFolioHoja nuevo, String usuario) {
        var pedido = pedidoRepository.findById(pedidoId).orElseThrow(this::noEncontrada);
        String folio = normalizar(nuevo.folio());
        if (folio.isEmpty()) throw new ValidationException("Captura el folio de la hoja");
        var existente = folioRepository.findByTipoAndFolio(nuevo.tipo(), folio);
        if (existente.isPresent()) {
            if (Objects.equals(existente.get().getPedido().getId(), pedidoId)) return mapear(existente.get());
            throw new ValidationException("La hoja de " + NOMBRES.get(nuevo.tipo()) + " Nº " + folio
                    + " ya se usó en la venta " + existente.get().getPedido().getFolio());
        }
        return mapear(folioRepository.save(FolioHojaVentaModel.builder()
                .pedido(pedido).tipo(nuevo.tipo()).folio(folio).registradoPor(usuario).build()));
    }

    static String normalizar(String folio) {
        return folio == null ? "" : folio.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /** El folio numérico más alto más uno, conservando los ceros a la izquierda ("0808" -> "0809"). */
    static String siguiente(List<String> folios) {
        String mayor = null;
        BigInteger valorMayor = null;
        for (String folio : folios) {
            if (folio == null || !folio.matches("\\d{1,30}")) continue;
            BigInteger valor = new BigInteger(folio);
            if (valorMayor == null || valor.compareTo(valorMayor) > 0) { valorMayor = valor; mayor = folio; }
        }
        if (valorMayor == null) return null;
        String texto = valorMayor.add(BigInteger.ONE).toString();
        return texto.length() < mayor.length() ? "0".repeat(mayor.length() - texto.length()) + texto : texto;
    }

    private FolioHoja mapear(FolioHojaVentaModel f) {
        return new FolioHoja(f.getId(), f.getTipo(), f.getFolio(), f.getRegistradoPor(), VentaService.instante(f.getFechaRegistro()));
    }

    private ResourceNotFoundException noEncontrada() { return new ResourceNotFoundException("Venta no encontrada"); }
}
