package com.mobilesco.mobilesco_back.modules.auth.application.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.mobilesco.mobilesco_back.modules.auth.domain.models.EstadoCuentaUsuario;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.EstadoInvitacionUsuario;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.InvitacionUsuarioModel;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.RolModel;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.UsuarioModel;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.in.api.dtos.InvitacionUsuarioCreateDTO;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.in.api.dtos.InvitacionUsuarioResponseDTO;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.in.api.dtos.RegistroInvitacionRequestDTO;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.AccesoAuditLogRepository;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.InvitacionUsuarioRepository;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.PermisoRepository;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.RolRepository;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.modules.empleado.infrastructure.out.persistence.repositories.EmpleadoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;

class AccesoServiceInvitacionTest {

    private static final String CORREO = "nueva@example.com";

    private UsuarioRepository usuarios;
    private InvitacionUsuarioRepository invitaciones;
    private AccesoService service;

    @BeforeEach
    void setUp() {
        usuarios = mock(UsuarioRepository.class);
        invitaciones = mock(InvitacionUsuarioRepository.class);
        EmpleadoRepository empleados = mock(EmpleadoRepository.class);
        RolRepository roles = mock(RolRepository.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        RolModel rol = new RolModel();
        rol.setName("ALMACEN");
        when(roles.findByName("ALMACEN")).thenReturn(Optional.of(rol));
        when(encoder.encode(anyString())).thenAnswer(i -> "hash:" + i.getArgument(0));
        when(usuarios.save(any())).thenAnswer(i -> i.getArgument(0));
        when(invitaciones.save(any())).thenAnswer(i -> i.getArgument(0));
        when(empleados.save(any())).thenAnswer(i -> i.getArgument(0));
        service = new AccesoService(usuarios, invitaciones, empleados, roles,
                mock(PermisoRepository.class), mock(AccesoAuditLogRepository.class), encoder,
                new InvitacionVigencia(7));
    }

    @Test
    void googleActivaLaCuentaConElRolDeLaInvitacion() {
        InvitacionUsuarioModel invitacion = invitacion(1);

        UsuarioModel usuario = service.activarConGoogle(identidad(CORREO));

        assertEquals(CORREO, usuario.getEmail());
        assertEquals("google-sub", usuario.getGoogleSubject());
        assertEquals(EstadoCuentaUsuario.ACTIVE, usuario.getEstadoCuenta());
        assertEquals("ALMACEN", usuario.getRoles().iterator().next().getName());
        assertEquals("Nueva", usuario.getEmpleado().getNombre());
        assertTrue(invitacion.isUsed());
    }

    @Test
    void googleRechazaSinInvitacionConVencidaYConUsada() {
        assertThrows(BadCredentialsException.class, () -> service.activarConGoogle(identidad("otro@example.com")));

        InvitacionUsuarioModel invitacion = invitacion(8);
        assertTrue(assertThrows(BadCredentialsException.class, () -> service.activarConGoogle(identidad(CORREO)))
                .getMessage().contains("venció"));

        invitacion.setCreatedAt(LocalDateTime.now());
        invitacion.setUsed(true);
        assertThrows(BadCredentialsException.class, () -> service.activarConGoogle(identidad(CORREO)));
        verify(usuarios, never()).save(any());
    }

    @Test
    void registroConContrasenaRechazaInvitacionVencida() {
        invitacion(8);
        assertThrows(BadRequestException.class, () -> service.registrar(registro()));
        verify(usuarios, never()).save(any());
    }

    @Test
    void registroConContrasenaNoVinculaGoogle() {
        InvitacionUsuarioModel invitacion = invitacion(1);
        assertEquals(CORREO, service.registrar(registro()).getCorreo());
        assertTrue(invitacion.isUsed());
        verify(usuarios).save(org.mockito.ArgumentMatchers.argThat(
                u -> u.getGoogleSubject() == null && "hash:secreta123".equals(u.getPasswordHash())));
    }

    @Test
    void renovarConservaElEnlaceVigenteYCambiaElVencido() {
        InvitacionUsuarioModel invitacion = invitacion(1);
        assertEquals("TOKEN", service.renovarInvitacion(5L, "admin@test").getToken());

        invitacion.setCreatedAt(LocalDateTime.now().minusDays(8));
        InvitacionUsuarioResponseDTO renovada = service.renovarInvitacion(5L, "admin@test");
        assertNotEquals("TOKEN", renovada.getToken());
        assertEquals(EstadoInvitacionUsuario.PENDING, renovada.getEstado());
    }

    @Test
    void noSePuedeCancelarUnaInvitacionUsada() {
        InvitacionUsuarioModel invitacion = invitacion(1);
        invitacion.setUsed(true);
        assertThrows(BadRequestException.class, () -> service.cancelarInvitacion(5L, "admin@test"));
        verify(invitaciones, never()).delete(any());

        invitacion.setUsed(false);
        service.cancelarInvitacion(5L, "admin@test");
        verify(invitaciones).delete(invitacion);
    }

    @Test
    void invitarSinApellidoMaternoNoGuardaNulo() {
        InvitacionUsuarioCreateDTO dto = new InvitacionUsuarioCreateDTO();
        dto.setEmail(CORREO);
        dto.setNombre("Nueva");
        dto.setApellidoPaterno("Persona");
        dto.setTelefono("7710000000");
        dto.setPuesto("Almacén");
        dto.setRol("ALMACEN");

        InvitacionUsuarioResponseDTO creada = service.crearInvitacion(dto, "admin@test");

        assertEquals("", creada.getApellidoMaterno());
        assertFalse(creada.isUsed());
        assertNull(creada.getCorreoEnviado());
    }

    private InvitacionUsuarioModel invitacion(int diasDeCreada) {
        InvitacionUsuarioModel invitacion = new InvitacionUsuarioModel();
        invitacion.setEmail(CORREO);
        invitacion.setNombre("Nueva");
        invitacion.setApellidoPaterno("Persona");
        invitacion.setApellidoMaterno("");
        invitacion.setTelefono("7710000000");
        invitacion.setPuesto("Almacén");
        invitacion.setRol("ALMACEN");
        invitacion.setToken("TOKEN");
        invitacion.setCreatedAt(LocalDateTime.now().minusDays(diasDeCreada));
        when(invitaciones.findByEmail(CORREO)).thenReturn(Optional.of(invitacion));
        when(invitaciones.findByToken("TOKEN")).thenReturn(Optional.of(invitacion));
        when(invitaciones.findById(5L)).thenReturn(Optional.of(invitacion));
        return invitacion;
    }

    private static GoogleIdentityService.Identity identidad(String correo) {
        return new GoogleIdentityService.Identity("google-sub", correo);
    }

    private static RegistroInvitacionRequestDTO registro() {
        RegistroInvitacionRequestDTO dto = new RegistroInvitacionRequestDTO();
        dto.setToken("TOKEN");
        dto.setEmail(CORREO);
        dto.setPassword("secreta123");
        return dto;
    }
}
