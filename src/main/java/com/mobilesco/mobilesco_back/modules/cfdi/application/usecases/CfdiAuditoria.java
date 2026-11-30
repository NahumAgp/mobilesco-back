package com.mobilesco.mobilesco_back.modules.cfdi.application.usecases;

import java.time.LocalDateTime;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.mobilesco.mobilesco_back.modules.cfdi.domain.models.FacturaCfdiEventoModel;
import com.mobilesco.mobilesco_back.modules.cfdi.infrastructure.out.persistence.repositories.FacturaCfdiEventoRepository;

import lombok.RequiredArgsConstructor;

/** Registra el historial de procesamiento de cada factura y resuelve el usuario actual. */
@Component
@RequiredArgsConstructor
public class CfdiAuditoria {

    private final FacturaCfdiEventoRepository eventoRepository;

    public void registrar(Long facturaId, String tipo, String detalle) {
        FacturaCfdiEventoModel evento = new FacturaCfdiEventoModel();
        evento.setFacturaId(facturaId);
        evento.setTipo(tipo);
        evento.setDetalle(detalle == null ? null : detalle.length() > 1000 ? detalle.substring(0, 1000) : detalle);
        evento.setUsuario(usuarioActual());
        evento.setFecha(LocalDateTime.now());
        eventoRepository.save(evento);
    }

    public String usuarioActual() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication.getName() == null || authentication.getName().isBlank()) {
            return "desconocido";
        }
        String nombre = authentication.getName().trim();
        return nombre.length() > 150 ? nombre.substring(0, 150) : nombre;
    }
}
