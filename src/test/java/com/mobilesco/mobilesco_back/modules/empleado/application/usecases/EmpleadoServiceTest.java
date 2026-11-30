package com.mobilesco.mobilesco_back.modules.empleado.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.RefreshTokenRepository;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.modules.areatrabajo.infrastructure.out.persistence.repositories.AreaTrabajoRepository;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.empleado.infrastructure.in.api.dtos.EmpleadoCreateDTO;
import com.mobilesco.mobilesco_back.modules.empleado.infrastructure.out.persistence.repositories.EmpleadoRepository;

class EmpleadoServiceTest {

    private EmpleadoRepository empleadoRepository;
    private AreaTrabajoRepository areaTrabajoRepository;
    private UsuarioRepository usuarioRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private EmpleadoService service;

    @BeforeEach
    void setUp() {
        empleadoRepository = mock(EmpleadoRepository.class);
        areaTrabajoRepository = mock(AreaTrabajoRepository.class);
        usuarioRepository = mock(UsuarioRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);

        service = new EmpleadoService(
                empleadoRepository,
                areaTrabajoRepository,
                usuarioRepository,
                refreshTokenRepository
        );
    }

    @Test
    void creaEmpleadoConCorreoDeContactoSinCuenta() {
        EmpleadoCreateDTO dto = new EmpleadoCreateDTO();
        dto.setNombre("Ana");
        dto.setApellidoPaterno("Lopez");
        dto.setApellidoMaterno("Diaz");
        dto.setTelefono("7712345678");
        dto.setFechaNacimiento("2000-05-20");
        dto.setEmail("ANA@EMPRESA.COM");

        EmpleadoModel empleadoGuardado = new EmpleadoModel();
        empleadoGuardado.setId(5L);
        empleadoGuardado.setNombre(dto.getNombre());
        empleadoGuardado.setApellidoPaterno(dto.getApellidoPaterno());
        empleadoGuardado.setApellidoMaterno(dto.getApellidoMaterno());
        empleadoGuardado.setTelefono(dto.getTelefono());
        empleadoGuardado.setFechaNacimiento(LocalDate.parse(dto.getFechaNacimiento()));
        empleadoGuardado.setActivo(true);
        empleadoGuardado.setEmail("ana@empresa.com");

        when(empleadoRepository.save(any(EmpleadoModel.class))).thenReturn(empleadoGuardado);
        when(usuarioRepository.findByEmpleado(any(EmpleadoModel.class))).thenReturn(Optional.empty());

        var response = service.crear(dto);

        org.mockito.Mockito.verify(usuarioRepository, org.mockito.Mockito.never()).save(any());
        assertEquals("ana@empresa.com", response.getCorreo());
        assertFalse(response.getTieneCuenta());
    }
}
