package com.mobilesco.mobilesco_back.modules.compra.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.CompraCreateDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.DetalleCompraCreateDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.DetalleCompraResponseDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CuentaPorPagarRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.kardex.application.usecases.KardexService;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;
import com.mobilesco.mobilesco_back.modules.proveedor.infrastructure.out.persistence.repositories.ProveedorRepository;

class CompraAutorTest {

    @Test
    void guardaElUsuarioQueCreoLaCompraYLoDevuelveEnElDetalle() {
        CompraRepository compras = mock(CompraRepository.class);
        ProveedorRepository proveedores = mock(ProveedorRepository.class);
        DetalleCompraRepository detalles = mock(DetalleCompraRepository.class);
        CuentaPorPagarRepository cuentas = mock(CuentaPorPagarRepository.class);
        DetalleCompraService detalleService = mock(DetalleCompraService.class);
        ComprobanteCompraService comprobantes = mock(ComprobanteCompraService.class);
        CompraAutorNombreService autores = mock(CompraAutorNombreService.class);
        CompraService service = new CompraService(compras, proveedores, mock(InsumoRepository.class),
                detalles, cuentas, detalleService, mock(KardexService.class), comprobantes,
                autores);
        when(autores.resolver("comprador@example.com")).thenReturn("Ana López");
        when(comprobantes.exigirDisponible(eq("comprobante-1"), eq("comprador@example.com")))
                .thenReturn(new com.mobilesco.mobilesco_back.modules.compra.domain.models.ComprobanteCompraModel());
        ProveedorModel proveedor = new ProveedorModel();
        proveedor.setActivo(true);
        proveedor.setRazonSocial("Proveedor Uno");
        when(proveedores.findById(2L)).thenReturn(Optional.of(proveedor));
        when(compras.save(any(CompraModel.class))).thenAnswer(invocation -> {
            CompraModel compra = invocation.getArgument(0);
            compra.setId(7L);
            return compra;
        });
        when(detalleService.crear(eq(7L), any())).thenReturn(
                DetalleCompraResponseDTO.builder().subtotal(10.0).build());
        when(detalles.findByCompraId(7L)).thenReturn(List.of());
        when(cuentas.findByCompraId(7L)).thenReturn(Optional.empty());
        CompraCreateDTO dto = new CompraCreateDTO();
        dto.setProveedorId(2L);
        dto.setFechaCompra(LocalDate.of(2026, 11, 9));
        dto.setMetodoPago("CONTADO");
        dto.setSubtotal(999.0);
        dto.setTotal(999.0);
        DetalleCompraCreateDTO partida = new DetalleCompraCreateDTO();
        partida.setInsumoId(8L);
        dto.setDetalles(List.of(partida));
        dto.setComprobanteId("comprobante-1");

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("comprador@example.com", "", List.of()));
        try {
            var respuesta = service.crear(dto);
            assertEquals("comprador@example.com", respuesta.getRealizadoPor());
            assertEquals("Ana López", respuesta.getRealizadoPorNombre());
            assertEquals(10.0, respuesta.getSubtotal());
            assertEquals(10.0, respuesta.getTotal());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
