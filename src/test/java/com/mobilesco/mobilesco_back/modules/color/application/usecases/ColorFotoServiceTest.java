package com.mobilesco.mobilesco_back.modules.color.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.mobilesco.mobilesco_back.modules.color.application.ports.ColorPersistencePort;
import com.mobilesco.mobilesco_back.modules.color.application.ports.ProductoColorValidationPort;
import com.mobilesco.mobilesco_back.modules.color.domain.models.ColorModel;
import com.mobilesco.mobilesco_back.modules.color.infrastructure.in.api.dtos.ColorResponseDTO;
import com.mobilesco.mobilesco_back.modules.color.domain.models.ColorVersionModel;
import com.mobilesco.mobilesco_back.modules.imagen.application.usecases.AlmacenamientoImagenesService;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;

class ColorFotoServiceTest {

    private ColorPersistencePort colores;
    private ProductoColorValidationPort productos;
    private AlmacenamientoImagenesService almacenamiento;
    private ColorServiceImpl service;
    private ColorModel nogal;
    private final MockMultipartFile archivo =
            new MockMultipartFile("archivo", "nogal.jpg", "image/jpeg", new byte[] {1, 2, 3});

    @BeforeEach
    void setUp() {
        colores = mock(ColorPersistencePort.class);
        productos = mock(ProductoColorValidationPort.class);
        almacenamiento = mock(AlmacenamientoImagenesService.class);
        service = new ColorServiceImpl(colores, productos, almacenamiento);
        nogal = new ColorModel();
        nogal.setId(7L);
        nogal.setCodigo("NO");
        nogal.setNombre("NOGAL");
        nogal.setHex("#6B4226");
        when(colores.findById(7L)).thenReturn(Optional.of(nogal));
        when(colores.save(any(ColorModel.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void subirFotoLaGuardaYConservaElHex() throws Exception {
        when(almacenamiento.guardarImagenColor(7L, archivo)).thenReturn("/uploads/colores/7/a.jpg");

        ColorResponseDTO dto = service.actualizarImagen(7L, archivo);

        assertEquals("/uploads/colores/7/a.jpg", dto.getUrlImagen());
        assertEquals("#6B4226", dto.getHex());
        verify(almacenamiento, never()).eliminarImagenPublica(any());
    }

    @Test
    void reemplazarFotoBorraElArchivoAnterior() throws Exception {
        nogal.setUrlImagen("/uploads/colores/7/vieja.jpg");
        when(almacenamiento.guardarImagenColor(7L, archivo)).thenReturn("/uploads/colores/7/nueva.jpg");

        ColorResponseDTO dto = service.actualizarImagen(7L, archivo);

        assertEquals("/uploads/colores/7/nueva.jpg", dto.getUrlImagen());
        verify(almacenamiento).eliminarImagenPublica("/uploads/colores/7/vieja.jpg");
    }

    @Test
    void archivoInvalidoNoCambiaElColor() throws Exception {
        nogal.setUrlImagen("/uploads/colores/7/vieja.jpg");
        when(almacenamiento.guardarImagenColor(7L, archivo))
                .thenThrow(new IllegalArgumentException("Tipo no permitido. Sube JPG, PNG o WEBP."));

        BadRequestException error = assertThrows(BadRequestException.class, () -> service.actualizarImagen(7L, archivo));

        assertEquals("Tipo no permitido. Sube JPG, PNG o WEBP.", error.getMessage());
        assertEquals("/uploads/colores/7/vieja.jpg", nogal.getUrlImagen());
        verify(colores, never()).save(any());
    }

    @Test
    void quitarFotoRegresaAlHex() throws Exception {
        nogal.setUrlImagen("/uploads/colores/7/vieja.jpg");

        ColorResponseDTO dto = service.eliminarImagen(7L);

        assertNull(dto.getUrlImagen());
        assertEquals("#6B4226", dto.getHex());
        verify(almacenamiento).eliminarImagenPublica("/uploads/colores/7/vieja.jpg");
    }

    @Test
    void eliminarColorBorraSuFoto() throws Exception {
        nogal.setUrlImagen("/uploads/colores/7/vieja.jpg");
        when(colores.existsById(7L)).thenReturn(true);
        when(productos.existsByColorId(7L)).thenReturn(false);

        service.eliminar(7L);

        verify(colores).deleteById(7L);
        verify(almacenamiento).eliminarImagenPublica("/uploads/colores/7/vieja.jpg");
    }

    private void conVersion(long id, String nombre, String url) {
        ColorVersionModel version = new ColorVersionModel();
        version.setId(id);
        version.setColor(nogal);
        version.setNombre(nombre);
        version.setUrlImagen(url);
        nogal.getVersiones().add(version);
    }

    @Test
    void versionConNombreLibreSeAgregaSinTocarElHex() throws Exception {
        when(almacenamiento.guardarImagenColor(7L, archivo)).thenReturn("/uploads/colores/7/tela.jpg");

        ColorResponseDTO dto = service.guardarVersion(7L, "  Tela   lisa ", archivo);

        assertEquals(1, dto.getVersiones().size());
        assertEquals("Tela lisa", dto.getVersiones().get(0).nombre());
        assertEquals("/uploads/colores/7/tela.jpg", dto.getVersiones().get(0).urlImagen());
        assertNull(dto.getUrlImagen());
        assertEquals("#6B4226", dto.getHex());
    }

    @Test
    void mismoNombreReemplazaLaFotoYBorraLaAnterior() throws Exception {
        conVersion(1L, "FORMAICA", "/uploads/colores/7/vieja.jpg");
        when(almacenamiento.guardarImagenColor(7L, archivo)).thenReturn("/uploads/colores/7/nueva.jpg");

        ColorResponseDTO dto = service.guardarVersion(7L, "formaica", archivo);

        assertEquals(1, dto.getVersiones().size());
        assertEquals("FORMAICA", dto.getVersiones().get(0).nombre());
        assertEquals("/uploads/colores/7/nueva.jpg", dto.getVersiones().get(0).urlImagen());
        verify(almacenamiento).eliminarImagenPublica("/uploads/colores/7/vieja.jpg");
    }

    @Test
    void versionSinNombreNoSeGuarda() throws Exception {
        assertThrows(BadRequestException.class, () -> service.guardarVersion(7L, "   ", archivo));
        verify(almacenamiento, never()).guardarImagenColor(any(), any());
    }

    @Test
    void quitarVersionSoloQuitaEsa() throws Exception {
        conVersion(1L, "FORMAICA", "/uploads/colores/7/formaica.jpg");
        conVersion(2L, "PANELART", "/uploads/colores/7/panelart.jpg");

        ColorResponseDTO dto = service.eliminarVersion(7L, 1L);

        assertEquals(1, dto.getVersiones().size());
        assertEquals("PANELART", dto.getVersiones().get(0).nombre());
        verify(almacenamiento).eliminarImagenPublica("/uploads/colores/7/formaica.jpg");
    }

    @Test
    void elProductoUsaLaFotoDeSuVersionYSinVersionEsColorSolido() {
        nogal.setUrlImagen("/uploads/colores/7/general.jpg");
        conVersion(1L, "Formaica brillante", "/uploads/colores/7/formaica.jpg");

        assertEquals("/uploads/colores/7/formaica.jpg", nogal.imagenPara("FORMAICA BRILLANTE"));
        assertNull(nogal.imagenPara("Tela"));
        assertNull(nogal.imagenPara(null));
    }
}
