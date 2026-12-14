package com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases;

import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.FolioHojaVentaModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.FormatoMembretadoModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.PedidoVentaModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.TipoHojaVenta;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.FolioHoja;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.FoliosHoja;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.NuevoFolioHoja;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.FolioHojaVentaRepository;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.FormatoMembretadoRepository;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.PedidoVentaRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;

/**
 * Empalme de folios: los formatos de papel ya vienen foliados de imprenta. El folio se captura una vez
 * y de ahí suma uno por cada hoja; al imprimir se registra en qué hoja salió cada documento.
 */
@Service @RequiredArgsConstructor
public class FolioHojaVentaService {
    private static final Map<TipoHojaVenta, String> NOMBRES = Map.of(
            TipoHojaVenta.PEDIDO, "pedido",
            TipoHojaVenta.ORDEN_PRODUCCION, "orden de producción",
            TipoHojaVenta.RECIBO_ENTREGA, "recibo de entrega");
    private static final Pattern TERMINA_EN_NUMERO = Pattern.compile("^(.*?)(\\d+)$");

    private final PedidoVentaRepository pedidoRepository;
    private final FolioHojaVentaRepository folioRepository;
    private final FormatoMembretadoRepository formatoRepository;

    @Transactional(readOnly = true)
    public FoliosHoja listar(Long pedidoId) {
        if (!pedidoRepository.existsById(pedidoId)) throw noEncontrada();
        var registros = folioRepository.findByPedidoIdOrderByFechaRegistroDesc(pedidoId).stream().map(this::mapear).toList();
        Map<TipoHojaVenta, String> siguientes = new EnumMap<>(TipoHojaVenta.class);
        for (FormatoMembretadoModel formato : formatoRepository.findAll()) {
            String siguiente = disponible(formato.getTipo(), formato.getFolioSiguiente());
            if (siguiente != null) siguientes.put(formato.getTipo(), siguiente);
        }
        return new FoliosHoja(registros, siguientes);
    }

    /**
     * Registra las hojas usadas (folios consecutivos si el documento ocupa varias) y avanza el folio.
     * Volver a imprimir en las mismas hojas no duplica el registro ni mueve el consecutivo.
     */
    @Transactional
    public List<FolioHoja> registrar(Long pedidoId, NuevoFolioHoja nuevo, String usuario) {
        var pedido = pedidoRepository.findById(pedidoId).orElseThrow(this::noEncontrada);
        var formato = bloquear(nuevo.tipo());
        LocalDateTime ahora = LocalDateTime.now();
        List<FolioHoja> registradas = new ArrayList<>();
        String folio = normalizar(nuevo.folio());
        if (folio.isEmpty()) throw new ValidationException("Captura el folio de la hoja");
        int hojas = nuevo.hojas() == null ? 1 : nuevo.hojas();
        for (int i = 0; i < hojas; i++) {
            if (i > 0) folio = siguiente(folio);
            if (folio == null) throw new ValidationException("El documento ocupa varias hojas: el folio debe terminar en número");
            registradas.add(mapear(registrarHoja(pedido, nuevo.tipo(), folio, usuario, ahora)));
        }
        String siguiente = siguiente(folio);
        if (siguiente != null && avanza(formato.getFolioSiguiente(), siguiente)) formato.setFolioSiguiente(siguiente);
        return registradas;
    }

    /** Corrige el folio que sigue, por ejemplo al echar a perder una hoja o abrir un paquete nuevo. */
    @Transactional
    public String ajustar(TipoHojaVenta tipo, String nuevo, String usuario) {
        String folio = normalizar(nuevo);
        if (siguiente(folio) == null) throw new ValidationException("El folio debe terminar en número para poder ir sumando");
        var formato = bloquear(tipo);
        folioRepository.findByTipoAndFolio(tipo, folio).ifPresent(f -> { throw yaUsada(f); });
        formato.setFolioSiguiente(folio);
        formato.setActualizadoPor(usuario);
        formato.setFechaActualizacion(LocalDateTime.now());
        return folio;
    }

    private FolioHojaVentaModel registrarHoja(PedidoVentaModel pedido, TipoHojaVenta tipo, String folio, String usuario, LocalDateTime fecha) {
        var existente = folioRepository.findByTipoAndFolio(tipo, folio);
        if (existente.isPresent()) {
            if (Objects.equals(existente.get().getPedido().getId(), pedido.getId())) return existente.get();
            throw yaUsada(existente.get());
        }
        return folioRepository.save(FolioHojaVentaModel.builder()
                .pedido(pedido).tipo(tipo).folio(folio).registradoPor(usuario).fechaRegistro(fecha).build());
    }

    static String normalizar(String folio) {
        return folio == null ? "" : folio.trim().replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    /** Suma uno al número final, conservando serie y ceros ("0808" -> "0809", "A-99" -> "A-100"). */
    static String siguiente(String folio) {
        var partes = TERMINA_EN_NUMERO.matcher(folio == null ? "" : folio);
        if (!partes.matches()) return null;
        String numero = partes.group(2);
        String texto = new BigInteger(numero).add(BigInteger.ONE).toString();
        return partes.group(1) + "0".repeat(Math.max(0, numero.length() - texto.length())) + texto;
    }

    /** El consecutivo sólo avanza: reimprimir una hoja vieja o de otra serie no lo mueve. */
    static boolean avanza(String actual, String nuevo) {
        if (actual == null) return true;
        var a = TERMINA_EN_NUMERO.matcher(actual);
        var b = TERMINA_EN_NUMERO.matcher(nuevo);
        return a.matches() && b.matches() && a.group(1).equals(b.group(1))
                && new BigInteger(b.group(2)).compareTo(new BigInteger(a.group(2))) > 0;
    }

    /** Salta los folios ya usados, que pueden quedar adelante al ajustar hacia atrás. */
    String disponible(TipoHojaVenta tipo, String folio) {
        String candidato = folio;
        while (candidato != null && folioRepository.existsByTipoAndFolio(tipo, candidato)) candidato = siguiente(candidato);
        return candidato;
    }

    private FormatoMembretadoModel bloquear(TipoHojaVenta tipo) {
        return formatoRepository.bloquear(tipo).orElseThrow(() -> new ResourceNotFoundException("Formato no encontrado"));
    }

    private ValidationException yaUsada(FolioHojaVentaModel hoja) {
        return new ValidationException("La hoja de " + NOMBRES.get(hoja.getTipo()) + " Nº " + hoja.getFolio()
                + " ya se usó en la venta " + hoja.getPedido().getFolio());
    }

    private FolioHoja mapear(FolioHojaVentaModel f) {
        return new FolioHoja(f.getId(), f.getTipo(), f.getFolio(), f.getRegistradoPor(), VentaService.instante(f.getFechaRegistro()));
    }

    private ResourceNotFoundException noEncontrada() { return new ResourceNotFoundException("Venta no encontrada"); }
}
