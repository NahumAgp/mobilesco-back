package com.mobilesco.mobilesco_back.modules.compra.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.ComprobanteCompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.ComprobanteCompraRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

class ComprobanteCompraServiceTest {

    @Test
    void cargaPdfYLoVinculaSoloAlUsuarioQueLoSubio() {
        ComprobanteCompraRepository repository = mock(ComprobanteCompraRepository.class);
        ComprobanteCompraService service = new ComprobanteCompraService(repository);
        var archivo = new MockMultipartFile("archivo", "factura.pdf", "application/pdf",
                "%PDF-1.4\n%%EOF".getBytes(StandardCharsets.US_ASCII));
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("comprador@example.com", "", List.of()));
        try {
            var cargado = service.subir(archivo);
            assertEquals("factura.pdf", cargado.nombre());
            assertEquals("application/pdf", cargado.tipo());

            ComprobanteCompraModel almacenado = new ComprobanteCompraModel();
            almacenado.setId(cargado.id());
            almacenado.setNombre(cargado.nombre());
            almacenado.setUsuario("comprador@example.com");
            almacenado.setFechaCarga(LocalDateTime.now());
            when(repository.findByIdForUpdate(cargado.id())).thenReturn(Optional.of(almacenado));
            assertThrows(ValidationException.class, () -> service.exigirDisponible(cargado.id(), "otro@example.com"));

            CompraModel compra = CompraModel.builder().id(7L).build();
            service.vincular(service.exigirDisponible(cargado.id(), "comprador@example.com"), compra);
            assertEquals(cargado.id(), compra.getComprobanteId());
            assertEquals("factura.pdf", compra.getComprobanteNombre());
            assertEquals(7L, almacenado.getCompraId());
            verify(repository).save(almacenado);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    void rechazaUnArchivoConTipoPdfPeroContenidoDistinto() {
        ComprobanteCompraRepository repository = mock(ComprobanteCompraRepository.class);
        ComprobanteCompraService service = new ComprobanteCompraService(repository);
        var archivo = new MockMultipartFile("archivo", "factura.pdf", "application/pdf",
                "contenido que no es pdf".getBytes(StandardCharsets.UTF_8));

        assertTrue(assertThrows(ValidationException.class, () -> service.subir(archivo))
                .getMessage().contains("PDF válido"));
    }
}
