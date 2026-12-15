package com.mobilesco.mobilesco_back.modules.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.mobilesco.mobilesco_back.MobilescoBackApplication;
import com.mobilesco.mobilesco_back.modules.auth.application.usecases.AccesoService;
import com.mobilesco.mobilesco_back.modules.auth.application.usecases.AuthService;
import com.mobilesco.mobilesco_back.modules.auth.application.usecases.GoogleIdentityService;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.in.api.dtos.InvitacionUsuarioCreateDTO;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.InvitacionUsuarioRepository;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;

/** Sin transaccion en la prueba: asi se ve lo mismo que en una peticion real (open-in-view=false). */
@SpringBootTest(classes = MobilescoBackApplication.class)
@ActiveProfiles("test")
class GoogleInvitacionIntegracionTest {

    private static final String CORREO = "google.invitada@example.com";

    @Autowired private AccesoService accesos;
    @Autowired private AuthService auth;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private InvitacionUsuarioRepository invitaciones;
    @MockitoBean private GoogleIdentityService google;

    @Test
    void invitadaEntraConGoogleSinRegistroPrevioYVuelveAEntrar() {
        when(google.verify("token-google"))
                .thenReturn(new GoogleIdentityService.Identity("sub-invitada", CORREO));
        assertThatThrownBy(() -> auth.loginGoogle("token-google")).isInstanceOf(BadCredentialsException.class);

        accesos.crearInvitacion(invitacion(), "admin@example.com");

        assertThat(auth.loginGoogle("token-google").accessToken()).isNotBlank();
        assertThat(invitaciones.findByEmail(CORREO).orElseThrow().isUsed()).isTrue();
        assertThat(usuarios.findByGoogleSubject("sub-invitada").orElseThrow().getEmpleado().getNombre()).isEqualTo("Invitada");
        assertThat(auth.me(CORREO).getRoles()).containsExactly("EMPLOYEE");

        assertThat(auth.loginGoogle("token-google").accessToken()).isNotBlank();
    }

    private static InvitacionUsuarioCreateDTO invitacion() {
        InvitacionUsuarioCreateDTO dto = new InvitacionUsuarioCreateDTO();
        dto.setEmail(CORREO);
        dto.setNombre("Invitada");
        dto.setApellidoPaterno("Google");
        dto.setTelefono("7710000000");
        dto.setPuesto("Auxiliar");
        dto.setRol("EMPLOYEE");
        return dto;
    }
}
