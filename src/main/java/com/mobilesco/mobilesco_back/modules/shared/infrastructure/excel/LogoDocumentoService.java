package com.mobilesco.mobilesco_back.modules.shared.infrastructure.excel;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.mobilesco.mobilesco_back.modules.configuracion.infrastructure.out.persistence.repositories.ConfiguracionSistemaRepository;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class LogoDocumentoService {
    private final ConfiguracionSistemaRepository configuracionRepository;

    @Value("${app.uploads.dir}")
    private String uploadsDir;

    @PostConstruct
    void configurarReportes() {
        ExcelReportBuilder.setLogoSupplier(this::logoPng);
    }

    public byte[] logoPng() {
        String url = configuracionRepository.findById(1L)
                .map(modelo -> modelo.getLogoDocumentosUrl()).orElse(null);
        if (url != null && url.startsWith("/uploads/empresa/logos/documentos/")) {
            String nombre = url.substring(url.lastIndexOf('/') + 1);
            if (nombre.matches("[a-fA-F0-9-]{36}\\.jpg")) {
                Path carpeta = Path.of(uploadsDir).toAbsolutePath().normalize()
                        .resolve("empresa/logos/documentos");
                Path archivo = carpeta.resolve(nombre).normalize();
                if (archivo.startsWith(carpeta) && Files.isRegularFile(archivo)) {
                    try (InputStream entrada = Files.newInputStream(archivo);
                         ByteArrayOutputStream salida = new ByteArrayOutputStream()) {
                        BufferedImage imagen = ImageIO.read(entrada);
                        if (imagen != null && ImageIO.write(imagen, "png", salida)) return salida.toByteArray();
                    } catch (IOException ignored) { /* Se usa el recurso oficial incluido. */ }
                }
            }
        }
        try (InputStream recurso = getClass().getResourceAsStream("/branding/logo-mobilesco.png")) {
            if (recurso == null) throw new IllegalStateException("Falta el logo oficial para documentos");
            return recurso.readAllBytes();
        } catch (IOException e) {
            throw new IllegalStateException("No se pudo cargar el logo oficial", e);
        }
    }
}
