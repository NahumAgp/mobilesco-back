package com.mobilesco.mobilesco_back.modules.almacen.application.usecases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.AnaquelAcomodoDTO;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.out.persistence.repositories.AlmacenRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.NotFoundException;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AcomodoAlmacenIntegracionTest {

    @Autowired private AcomodoAlmacenService service;
    @Autowired private AlmacenRepository almacenes;

    @Test
    void guardaElOrdenYLoReemplazaSinTocarOtrosAlmacenes() {
        Long generales = id("generales");
        Long herreria = id("herreria");
        service.guardar(herreria, List.of(anaquel("A", "Entrada")));
        service.guardar(generales, List.of(anaquel("C", "Pared 1"), anaquel("N", "Pared 1"), anaquel("Ñ", null)));

        assertThat(service.guardar(generales, List.of(
                anaquel("ñ", "  Pared   2 "), anaquel("N", "Pared 2"), anaquel(" c ", " "))))
                .containsExactly(anaquel("Ñ", "Pared 2"), anaquel("N", "Pared 2"), anaquel("C", null));
        assertThat(service.obtener(herreria)).containsExactly(anaquel("A", "Entrada"));

        assertThat(service.guardar(generales, List.of())).isEmpty();
    }

    @Test
    void rechazaAnaquelesRepetidosYAlmacenInexistente() {
        assertThatThrownBy(() -> service.guardar(id("generales"), List.of(anaquel("A", "Pared 1"), anaquel("a ", "Pared 2"))))
                .isInstanceOf(BadRequestException.class).hasMessageContaining("A está repetido");
        assertThatThrownBy(() -> service.guardar(-1L, List.of())).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.obtener(-1L)).isInstanceOf(NotFoundException.class);
    }

    private Long id(String nombre) {
        return almacenes.findByNombreNormalizado(nombre).orElseThrow().getId();
    }

    private static AnaquelAcomodoDTO anaquel(String codigo, String zona) {
        return new AnaquelAcomodoDTO(codigo, zona);
    }
}
