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
import com.mobilesco.mobilesco_back.modules.color.domain.models.ColorMaterialModel;
import com.mobilesco.mobilesco_back.modules.material.domain.models.MaterialModel;
import com.mobilesco.mobilesco_back.modules.material.infrastructure.out.persistence.repositories.MaterialRepository;
import com.mobilesco.mobilesco_back.modules.imagen.application.usecases.AlmacenamientoImagenesService;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;

class ColorFotoServiceTest {

    private ColorPersistencePort colores;
    private ProductoColorValidationPort productos;
    private AlmacenamientoImagenesService almacenamiento;
    private MaterialRepository materiales;
    private ColorServiceImpl service;
    private MaterialModel panelart;
    private MaterialModel polipropileno;
    private ColorModel nogal;
    private final MockMultipartFile archivo =
            new MockMultipartFile("archivo", "nogal.jpg", "image/jpeg", new byte[] {1, 2, 3});

    @BeforeEach
    void setUp() {
        colores = mock(ColorPersistencePort.class);
        productos = mock(ProductoColorValidationPort.class);
        almacenamiento = mock(AlmacenamientoImagenesService.class);
        materiales = mock(MaterialRepository.class);
        service = new ColorServiceImpl(colores, productos, almacenamiento, materiales);
        panelart = material(4L, "PANELART");
        polipropileno = material(5L, "POLIPROPILENO");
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

    private MaterialModel material(long id, String nombre) {
        MaterialModel material = new MaterialModel();
        material.setId(id);
        material.setNombre(nombre);
        when(materiales.findById(id)).thenReturn(Optional.of(material));
        return material;
    }

    private ColorMaterialModel enMaterial(MaterialModel material, String url) {
        ColorMaterialModel liga = nogal.ligar(material);
        liga.setUrlImagen(url);
        return liga;
    }

    @Test
    void agregarAUnMaterialLoDejaEnColorSolido() {
        ColorResponseDTO dto = service.agregarMaterial(7L, 4L);

        assertEquals(1, dto.getMateriales().size());
        assertEquals("PANELART", dto.getMateriales().get(0).materialNombre());
        assertNull(dto.getMateriales().get(0).urlImagen());
        // Agregarlo otra vez no lo duplica.
        assertEquals(1, service.agregarMaterial(7L, 4L).getMateriales().size());
    }

    @Test
    void fotoEnUnMaterialLoAgregaYReemplazaLaAnterior() throws Exception {
        when(almacenamiento.guardarImagenColor(7L, archivo)).thenReturn("/uploads/colores/7/panelart.jpg");

        ColorResponseDTO dto = service.guardarImagenMaterial(7L, 4L, archivo);

        assertEquals("/uploads/colores/7/panelart.jpg", dto.getMateriales().get(0).urlImagen());
        assertEquals("#6B4226", dto.getHex());

        when(almacenamiento.guardarImagenColor(7L, archivo)).thenReturn("/uploads/colores/7/nueva.jpg");
        dto = service.guardarImagenMaterial(7L, 4L, archivo);
        assertEquals(1, dto.getMateriales().size());
        assertEquals("/uploads/colores/7/nueva.jpg", dto.getMateriales().get(0).urlImagen());
        verify(almacenamiento).eliminarImagenPublica("/uploads/colores/7/panelart.jpg");
    }

    @Test
    void quitarLaFotoLoDejaEnElMaterialEnColorSolido() throws Exception {
        enMaterial(panelart, "/uploads/colores/7/panelart.jpg");

        ColorResponseDTO dto = service.eliminarImagenMaterial(7L, 4L);

        assertEquals(1, dto.getMateriales().size());
        assertNull(dto.getMateriales().get(0).urlImagen());
        verify(almacenamiento).eliminarImagenPublica("/uploads/colores/7/panelart.jpg");
    }

    @Test
    void quitarDeUnMaterialSoloQuitaEseYNoSiHayProductos() throws Exception {
        enMaterial(panelart, "/uploads/colores/7/panelart.jpg");
        enMaterial(polipropileno, null);
        when(productos.existsByColorIdAndMaterialId(7L, 5L)).thenReturn(true);

        assertThrows(BadRequestException.class, () -> service.quitarMaterial(7L, 5L));

        ColorResponseDTO dto = service.quitarMaterial(7L, 4L);
        assertEquals(1, dto.getMateriales().size());
        assertEquals("POLIPROPILENO", dto.getMateriales().get(0).materialNombre());
        verify(almacenamiento).eliminarImagenPublica("/uploads/colores/7/panelart.jpg");
    }

    @Test
    void cadaMaterialUsaSuFotoOSuHex() {
        enMaterial(panelart, "/uploads/colores/7/panelart.jpg");
        enMaterial(polipropileno, null);

        assertEquals("/uploads/colores/7/panelart.jpg", nogal.imagenPara(4L));
        assertNull(nogal.imagenPara(5L));
        assertNull(nogal.imagenPara(99L));
    }
}
