package com.mobilesco.mobilesco_back.modules.compra.application.usecases;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.CompraCreateDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.DetalleCompraCreateDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CuentaPorPagarRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.kardex.application.usecases.KardexService;
import com.mobilesco.mobilesco_back.modules.proveedor.domain.models.ProveedorModel;
import com.mobilesco.mobilesco_back.modules.proveedor.infrastructure.out.persistence.repositories.ProveedorRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

class CompraComprobanteRequeridoTest {

    @Test
    void noCreaCompraSinComprobanteCargado() {
        CompraRepository compras = mock(CompraRepository.class);
        ProveedorRepository proveedores = mock(ProveedorRepository.class);
        ComprobanteCompraService comprobantes = mock(ComprobanteCompraService.class);
        CompraService service = new CompraService(compras, proveedores, mock(InsumoRepository.class),
                mock(DetalleCompraRepository.class), mock(CuentaPorPagarRepository.class),
                mock(DetalleCompraService.class), mock(KardexService.class), comprobantes,
                mock(CompraAutorNombreService.class));
        ProveedorModel proveedor = new ProveedorModel();
        proveedor.setActivo(true);
        when(proveedores.findById(2L)).thenReturn(Optional.of(proveedor));
        when(comprobantes.exigirDisponible(null, "desconocido"))
                .thenThrow(new ValidationException("Carga un comprobante antes de guardar la compra"));
        CompraCreateDTO dto = new CompraCreateDTO();
        dto.setProveedorId(2L);
        dto.setFechaCompra(LocalDate.now());
        dto.setDetalles(List.of(new DetalleCompraCreateDTO()));

        assertThrows(ValidationException.class, () -> service.crear(dto));
        verify(compras, never()).save(any(CompraModel.class));
    }

    @Test
    void noConfirmaBorradorSinComprobante() {
        CompraRepository compras = mock(CompraRepository.class);
        CompraService service = new CompraService(compras, mock(ProveedorRepository.class),
                mock(InsumoRepository.class), mock(DetalleCompraRepository.class),
                mock(CuentaPorPagarRepository.class), mock(DetalleCompraService.class),
                mock(KardexService.class), mock(ComprobanteCompraService.class),
                mock(CompraAutorNombreService.class));
        CompraModel borrador = CompraModel.builder().id(7L).estado("BORRADOR").activo(true).build();
        when(compras.findByIdForUpdate(7L)).thenReturn(Optional.of(borrador));

        assertThrows(ValidationException.class, () -> service.confirmarBorrador(7L));
        verify(compras, never()).save(any(CompraModel.class));
    }
}
