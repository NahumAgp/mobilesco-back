package com.mobilesco.mobilesco_back.modules.pedidoventa.application.usecases;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import javax.imageio.ImageIO;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.FondoFormatoModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.FormatoMembretadoModel;
import com.mobilesco.mobilesco_back.modules.pedidoventa.domain.models.TipoHojaVenta;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.in.api.dtos.VentaDTO.FormatoMembretado;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.FondoFormatoRepository;
import com.mobilesco.mobilesco_back.modules.pedidoventa.infrastructure.out.persistence.repositories.FormatoMembretadoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/** Acomodo de los campos de cada formato membretado y escaneo que sirve de guía. */
@Service @RequiredArgsConstructor
public class FormatoMembretadoService {
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final long MAX_PIXELES = 12_000_000;
    private static final Map<String, String> FORMATOS = Map.of("jpeg", "image/jpeg", "png", "image/png");

    private final FormatoMembretadoRepository repository;
    private final FondoFormatoRepository fondoRepository;
    private final FolioHojaVentaService folioService;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public List<FormatoMembretado> listar() {
        var fondos = fondoRepository.resumenes().stream()
                .collect(Collectors.toMap(FondoFormatoRepository.Resumen::tipo, FondoFormatoRepository.Resumen::fecha));
        return repository.findAll().stream().map(f -> mapear(f, fondos.get(f.getTipo()))).toList();
    }

    /** Guarda el acomodo; vacío regresa al original. */
    @Transactional
    public void guardarDiseno(TipoHojaVenta tipo, String diseno, String usuario) {
        var formato = exigir(tipo);
        String texto = diseno == null || diseno.isBlank() ? null : diseno;
        if (texto != null) validarJson(texto);
        formato.setDiseno(texto);
        formato.setActualizadoPor(usuario);
        formato.setFechaActualizacion(LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public FondoFormatoModel fondo(TipoHojaVenta tipo) {
        return fondoRepository.findById(tipo).orElseThrow(() -> new ResourceNotFoundException("El formato no tiene escaneo"));
    }

    @Transactional
    public void guardarFondo(TipoHojaVenta tipo, MultipartFile archivo, String usuario) {
        exigir(tipo);
        if (archivo == null || archivo.isEmpty()) throw new ValidationException("Selecciona el escaneo de la hoja");
        if (archivo.getSize() > MAX_BYTES) throw new ValidationException("El escaneo no puede superar 5 MB");
        try {
            byte[] contenido = archivo.getBytes();
            fondoRepository.save(FondoFormatoModel.builder().tipo(tipo).tipoContenido(tipoReal(contenido)).contenido(contenido)
                    .actualizadoPor(usuario).fechaActualizacion(LocalDateTime.now()).build());
        } catch (IOException e) {
            throw new ValidationException("No se pudo leer el escaneo; vuelve a seleccionarlo");
        }
    }

    @Transactional
    public void quitarFondo(TipoHojaVenta tipo) { fondoRepository.deleteById(tipo); }

    private void validarJson(String texto) {
        try {
            if (!objectMapper.readTree(texto).isObject()) throw new ValidationException("El diseño del formato no es válido");
        } catch (JacksonException e) {
            throw new ValidationException("El diseño del formato no es válido");
        }
    }

    /** El tipo sale del contenido, no del nombre ni de lo que declare el navegador. */
    private String tipoReal(byte[] contenido) throws IOException {
        try (var stream = ImageIO.createImageInputStream(new ByteArrayInputStream(contenido))) {
            var lectores = ImageIO.getImageReaders(stream);
            if (!lectores.hasNext()) throw new ValidationException("El escaneo debe ser una imagen JPG o PNG");
            var lector = lectores.next();
            try {
                lector.setInput(stream, true, true);
                String tipo = FORMATOS.get(lector.getFormatName().toLowerCase(java.util.Locale.ROOT).replace("jpg", "jpeg"));
                if (tipo == null) throw new ValidationException("El escaneo debe ser una imagen JPG o PNG");
                if ((long) lector.getWidth(0) * lector.getHeight(0) > MAX_PIXELES) throw new ValidationException("El escaneo es demasiado grande");
                return tipo;
            } finally { lector.dispose(); }
        }
    }

    private FormatoMembretadoModel exigir(TipoHojaVenta tipo) {
        return repository.findById(tipo).orElseThrow(() -> new ResourceNotFoundException("Formato no encontrado"));
    }

    private FormatoMembretado mapear(FormatoMembretadoModel f, LocalDateTime fondo) {
        return new FormatoMembretado(f.getTipo(), folioService.disponible(f.getTipo(), f.getFolioSiguiente()), f.getDiseno(),
                fondo == null ? null : VentaService.instante(fondo));
    }
}
