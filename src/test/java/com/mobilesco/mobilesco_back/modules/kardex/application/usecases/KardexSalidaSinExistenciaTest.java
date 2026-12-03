package com.mobilesco.mobilesco_back.modules.kardex.application.usecases;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.CompraRepository;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.DetalleCompraRepository;
import com.mobilesco.mobilesco_back.modules.insumo.domain.models.InsumoModel;
import com.mobilesco.mobilesco_back.modules.insumo.infrastructure.out.persistence.repositories.InsumoRepository;
import com.mobilesco.mobilesco_back.modules.kardex.domain.models.MovimientoInsumoModel;
import com.mobilesco.mobilesco_back.modules.kardex.infrastructure.out.persistence.repositories.KardexRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;
import com.mobilesco.mobilesco_back.modules.unidadmedida.domain.models.UnidadMedidaModel;

class KardexSalidaSinExistenciaTest {
    @Test
    void conservaSaldoNegativoPeroRechazaSaldoInconsistente() {
        KardexRepository movimientos = mock(KardexRepository.class);
        InsumoRepository insumos = mock(InsumoRepository.class);
        KardexService service = new KardexService(movimientos, insumos,
                mock(CompraRepository.class), mock(DetalleCompraRepository.class));
        InsumoModel insumo = new InsumoModel();
        insumo.setId(5L);
        UnidadMedidaModel unidad = new UnidadMedidaModel();
        unidad.setSimbolo("pza");
        insumo.setUnidadMedida(unidad);
        when(insumos.findById(5L)).thenReturn(Optional.of(insumo));
        when(movimientos.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.registrarSalidaAlmacen(5L, 3.0, 0.0, 7L, null, 0.0, -3.0);
        verify(movimientos).save(any(MovimientoInsumoModel.class));
        assertThrows(ValidationException.class,
                () -> service.registrarSalidaAlmacen(5L, 3.0, 0.0, 7L, null, 0.0, -2.0));
    }
}
