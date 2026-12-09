package com.mobilesco.mobilesco_back.modules.producto.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.mobilesco.mobilesco_back.modules.cotizacion.application.usecases.CotizacionService;
import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.in.api.dtos.ProductoCotizableDTO;
import com.mobilesco.mobilesco_back.modules.modelo.domain.models.ModeloModel;
import com.mobilesco.mobilesco_back.modules.modelo.infrastructure.out.persistence.repositories.ModeloRepository;
import com.mobilesco.mobilesco_back.modules.producto.domain.models.ProductoModel;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.in.api.dtos.ModeloAvanceDTO;
import com.mobilesco.mobilesco_back.modules.producto.infrastructure.out.persistence.repositories.ProductoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;

@ExtendWith(MockitoExtension.class)
class ModeloAvanceServiceTest {

    @Mock private ModeloRepository modeloRepository;
    @Mock private ProductoRepository productoRepository;
    @Mock private CotizacionService cotizacionService;
    @InjectMocks private ModeloAvanceService service;

    @Test
    void resumeLasVariantesActivasListasYSinImagen() {
        ModeloModel modelo = new ModeloModel();
        modelo.setId(5L);
        modelo.setNombre("SILLA ARP");
        ProductoModel lista = producto(1L, "B-SKU", true);
        ProductoModel incompleta = producto(2L, "A-SKU", true);
        ProductoModel inactiva = producto(3L, "C-SKU", false);

        when(modeloRepository.findById(5L)).thenReturn(Optional.of(modelo));
        when(productoRepository.findByModeloId(5L)).thenReturn(List.of(lista, incompleta, inactiva));
        when(cotizacionService.evaluarCotizable(lista)).thenReturn(cotizable(true, "/img/1.webp", List.of()));
        when(cotizacionService.evaluarCotizable(incompleta))
                .thenReturn(cotizable(false, null, List.of("No cotizable: falta operaciones")));
        when(cotizacionService.evaluarCotizable(inactiva)).thenReturn(cotizable(true, null, List.of()));

        ModeloAvanceDTO avance = service.obtener(5L);

        assertEquals(2, avance.getTotalVariantes());
        assertEquals(1, avance.getListasParaCotizar());
        assertEquals(1, avance.getSinImagen());
        assertEquals(List.of("A-SKU", "B-SKU", "C-SKU"),
                avance.getVariantes().stream().map(ModeloAvanceDTO.VarianteAvanceDTO::getSku).toList());
        assertEquals(List.of("No cotizable: falta operaciones"), avance.getVariantes().get(0).getFaltantes());
        assertTrue(avance.getVariantes().get(1).isTieneImagen());
        assertFalse(avance.getVariantes().get(2).isCotizable(), "una variante inactiva no se cuenta como lista");
    }

    @Test
    void modeloInexistente() {
        when(modeloRepository.findById(9L)).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.obtener(9L));
    }

    private ProductoModel producto(Long id, String sku, boolean activo) {
        ProductoModel producto = new ProductoModel();
        producto.setId(id);
        producto.setSku(sku);
        producto.setActivo(activo);
        return producto;
    }

    private ProductoCotizableDTO cotizable(boolean cotizable, String imagen, List<String> faltantes) {
        return ProductoCotizableDTO.builder().cotizable(cotizable).imagenPrincipalUrl(imagen)
                .costoTotal(cotizable ? new BigDecimal("100.00") : BigDecimal.ZERO).faltantes(faltantes).build();
    }
}
