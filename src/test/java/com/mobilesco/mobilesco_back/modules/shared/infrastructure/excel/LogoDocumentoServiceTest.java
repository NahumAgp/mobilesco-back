package com.mobilesco.mobilesco_back.modules.shared.infrastructure.excel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;

import com.mobilesco.mobilesco_back.modules.configuracion.domain.models.ConfiguracionSistemaModel;
import com.mobilesco.mobilesco_back.modules.configuracion.infrastructure.out.persistence.repositories.ConfiguracionSistemaRepository;

class LogoDocumentoServiceTest {
    @TempDir Path temporal;

    @Test
    void usaLogoConfiguradoYRecurreAlOficialSiFalta() throws Exception {
        var repository = mock(ConfiguracionSistemaRepository.class);
        var config = new ConfiguracionSistemaModel();
        config.setLogoDocumentosUrl("/uploads/empresa/logos/documentos/123e4567-e89b-12d3-a456-426614174000.jpg");
        when(repository.findById(1L)).thenReturn(Optional.of(config));
        var service = new LogoDocumentoService(repository);
        ReflectionTestUtils.setField(service, "uploadsDir", temporal.toString());
        Path carpeta = temporal.resolve("empresa/logos/documentos");
        Files.createDirectories(carpeta);
        var imagen = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        imagen.setRGB(0, 0, 0xFF3300);
        Path archivo = carpeta.resolve("123e4567-e89b-12d3-a456-426614174000.jpg");
        ImageIO.write(imagen, "jpg", archivo.toFile());

        var configurado = ImageIO.read(new java.io.ByteArrayInputStream(service.logoPng()));
        assertEquals(3, configurado.getWidth());
        assertEquals(2, configurado.getHeight());

        Files.delete(archivo);
        try (var oficial = getClass().getResourceAsStream("/branding/logo-mobilesco.png")) {
            assertArrayEquals(oficial.readAllBytes(), service.logoPng());
        }
    }
}
