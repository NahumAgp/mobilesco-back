package com.mobilesco.mobilesco_back.modules.compra.application.usecases;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.mobilesco.mobilesco_back.modules.compra.domain.models.CompraModel;
import com.mobilesco.mobilesco_back.modules.compra.domain.models.ComprobanteCompraModel;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.dtos.ComprobanteCargadoDTO;
import com.mobilesco.mobilesco_back.modules.compra.infrastructure.out.persistence.repositories.ComprobanteCompraRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ComprobanteCompraService {
    private static final long MAX_BYTES = 10L * 1024 * 1024;
    private static final long MAX_PIXELS = 25_000_000;
    private static final Map<String, Set<String>> EXTENSIONES = Map.of(
            "application/pdf", Set.of("pdf"),
            "image/jpeg", Set.of("jpg", "jpeg"),
            "image/png", Set.of("png"),
            "image/webp", Set.of("webp"));
    private final ComprobanteCompraRepository repository;

    @Transactional
    public ComprobanteCargadoDTO subir(MultipartFile archivo) {
        if (archivo == null || archivo.isEmpty()) {
            throw new ValidationException("Selecciona una imagen o un PDF del comprobante");
        }
        if (archivo.getSize() > MAX_BYTES) {
            throw new ValidationException("El comprobante no puede superar 10 MB");
        }
        String nombre = archivo.getOriginalFilename();
        if (nombre == null || nombre.isBlank() || nombre.length() > 128
                || nombre.contains("/") || nombre.contains("\\")
                || nombre.chars().anyMatch(Character::isISOControl)) {
            throw new ValidationException("El nombre del comprobante no es válido");
        }
        String tipo = archivo.getContentType() == null ? "" : archivo.getContentType().toLowerCase(Locale.ROOT);
        int punto = nombre.lastIndexOf('.');
        String extension = punto > 0 ? nombre.substring(punto + 1).toLowerCase(Locale.ROOT) : "";
        if (!EXTENSIONES.getOrDefault(tipo, Set.of()).contains(extension)) {
            throw new ValidationException("Sube una imagen JPG, PNG, WebP o un PDF válido");
        }
        try {
            byte[] contenido = archivo.getBytes();
            if (contenido.length == 0 || contenido.length > MAX_BYTES) {
                throw new ValidationException("El comprobante está vacío o supera 10 MB");
            }
            validarContenido(contenido, tipo);
            LocalDateTime ahora = LocalDateTime.now();
            repository.deleteByCompraIdIsNullAndFechaCargaBefore(ahora.minusDays(7));
            ComprobanteCompraModel comprobante = new ComprobanteCompraModel();
            comprobante.setId(UUID.randomUUID().toString());
            comprobante.setUsuario(usuarioActual());
            comprobante.setNombre(nombre);
            comprobante.setTipo(tipo);
            comprobante.setContenido(contenido);
            comprobante.setFechaCarga(ahora);
            repository.save(comprobante);
            return new ComprobanteCargadoDTO(comprobante.getId(), nombre, tipo, contenido.length);
        } catch (IOException e) {
            throw new ValidationException("No se pudo leer el comprobante; vuelve a seleccionarlo");
        }
    }

    @Transactional
    public ComprobanteCompraModel exigirDisponible(String id, String usuario) {
        if (id == null || id.isBlank()) {
            throw new ValidationException("Carga un comprobante antes de guardar la compra");
        }
        ComprobanteCompraModel comprobante = repository.findByIdForUpdate(id)
                .orElseThrow(() -> new ValidationException("El comprobante no está disponible; vuelve a cargarlo"));
        if (comprobante.getCompraId() != null || !comprobante.getUsuario().equals(usuario)
                || comprobante.getFechaCarga().isBefore(LocalDateTime.now().minusDays(7))) {
            throw new ValidationException("El comprobante no está disponible; vuelve a cargarlo");
        }
        return comprobante;
    }

    @Transactional
    public void vincular(ComprobanteCompraModel comprobante, CompraModel compra) {
        if (compra.getComprobanteId() != null) {
            throw new ValidationException("La compra ya tiene un comprobante asociado");
        }
        comprobante.setCompraId(compra.getId());
        compra.setComprobanteId(comprobante.getId());
        compra.setComprobanteNombre(comprobante.getNombre());
        repository.save(comprobante);
    }

    @Transactional(readOnly = true)
    public ComprobanteCompraModel obtenerDeCompra(Long compraId) {
        return repository.findByCompraId(compraId)
                .orElseThrow(() -> new ResourceNotFoundException("La compra no tiene comprobante"));
    }

    private String usuarioActual() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getName() != null
                ? authentication.getName() : "desconocido";
    }

    private void validarContenido(byte[] contenido, String tipo) throws IOException {
        if ("application/pdf".equals(tipo)) {
            String finalArchivo = new String(contenido, Math.max(0, contenido.length - 1024),
                    Math.min(1024, contenido.length), java.nio.charset.StandardCharsets.US_ASCII);
            if (contenido.length < 10
                    || !new String(contenido, 0, 5, java.nio.charset.StandardCharsets.US_ASCII).equals("%PDF-")
                    || !finalArchivo.contains("%%EOF")) {
                throw new ValidationException("El contenido del archivo no es un PDF válido");
            }
            return;
        }
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(contenido))) {
            if (stream == null) throw new ValidationException("La imagen no se pudo leer");
            var lectores = ImageIO.getImageReaders(stream);
            if (!lectores.hasNext()) throw new ValidationException("El contenido no es una imagen válida");
            ImageReader lector = lectores.next();
            try {
                lector.setInput(stream, true, true);
                String formato = lector.getFormatName().toLowerCase(Locale.ROOT);
                String tipoReal = "jpg".equals(formato) || "jpeg".equals(formato) ? "image/jpeg"
                        : "png".equals(formato) ? "image/png"
                        : "webp".equals(formato) ? "image/webp" : "";
                if (!tipo.equals(tipoReal) || (long) lector.getWidth(0) * lector.getHeight(0) > MAX_PIXELS) {
                    throw new ValidationException("El formato o tamaño real de la imagen no es válido");
                }
                if (lector.read(0) == null) throw new ValidationException("La imagen no se pudo leer");
            } finally {
                lector.dispose();
            }
        }
    }
}
