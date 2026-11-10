package com.mobilesco.mobilesco_back.modules.compra.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.auth.domain.models.UsuarioModel;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;

class CompraAutorNombreServiceTest {

    @Test
    void resuelveNombreCompletoDelEmpleadoPorCorreoHistorico() {
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        UsuarioModel usuario = new UsuarioModel();
        usuario.setEmpleado(EmpleadoModel.builder()
                .nombre("Ana María").apellidoPaterno("López").apellidoMaterno("Ruiz").build());
        when(usuarios.findOneByEmail("ana@example.com")).thenReturn(Optional.of(usuario));

        assertEquals("Ana María López Ruiz", new CompraAutorNombreService(usuarios).resolver("ana@example.com"));
    }

    @Test
    void noInventaNombreCuandoNoExisteUsuario() {
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        when(usuarios.findOneByEmail("baja@example.com")).thenReturn(Optional.empty());

        assertNull(new CompraAutorNombreService(usuarios).resolver("baja@example.com"));
    }
}
