package com.mobilesco.mobilesco_back.modules.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;

import com.mobilesco.mobilesco_back.MobilescoBackApplication;
import com.mobilesco.mobilesco_back.modules.auth.application.usecases.AccesoService;
import com.mobilesco.mobilesco_back.modules.auth.application.usecases.AuthService;
import com.mobilesco.mobilesco_back.modules.auth.application.usecases.GoogleIdentityService;
import com.mobilesco.mobilesco_back.modules.auth.application.usecases.PasswordRecoveryService;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.UsuarioModel;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.in.api.dtos.UsuarioCreateDTO;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;

@SpringBootTest(classes = MobilescoBackApplication.class, properties = {
        "spring.mail.host=smtp.test", "management.health.mail.enabled=false", "security.password-reset.from=erp@example.com",
        "security.password-reset.base-url=https://erp.example.com/"})
@ActiveProfiles("test")
class RecuperacionContrasenaIntegracionTest {

    @Autowired private AccesoService accesos;
    @Autowired private AuthService auth;
    @Autowired private PasswordRecoveryService recuperacion;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private WebApplicationContext web;
    @MockitoBean private GoogleIdentityService google;
    @MockitoBean private JavaMailSender correo;

    private static int consecutivo;
    private String email;

    @BeforeEach
    void cuenta() {
        email = "recupera" + (++consecutivo) + "@example.com";
        UsuarioCreateDTO dto = new UsuarioCreateDTO();
        dto.setEmail(email);
        dto.setPassword("anterior123");
        dto.setRoles(List.of("EMPLOYEE"));
        accesos.crearUsuario(dto, "admin@example.com");
        when(google.verify("token")).thenReturn(new GoogleIdentityService.Identity("sub-" + email, email));
    }

    @Test
    void conGoogleCambiaLaContrasenaYElTokenSirveUnaVez() {
        String token = recuperacion.emitirToken(auth.identificarConGoogle("token"));

        recuperacion.reset(token, "nueva12345");

        assertThat(auth.login(email, "nueva12345").accessToken()).isNotBlank();
        assertThatThrownBy(() -> auth.login(email, "anterior123")).isInstanceOf(AuthenticationException.class);
        assertThatThrownBy(() -> recuperacion.reset(token, "otra123456")).isInstanceOf(ResponseStatusException.class);
    }

    @Test
    void elEndpointEsPublicoYNoIniciaSesion() throws Exception {
        MockMvc http = MockMvcBuilders.webAppContextSetup(web).apply(springSecurity()).build();
        when(google.verify("falso")).thenThrow(new BadCredentialsException("Google no confirmó la cuenta"));

        http.perform(post("/api/v1/auth/password-recovery/google").contentType("application/json").content("{\"idToken\":\"token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().doesNotExist("Set-Cookie"));
        http.perform(post("/api/v1/auth/password-recovery/google").contentType("application/json").content("{\"idToken\":\"falso\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void conGoogleRechazaCorreoSinCuentaYCuentaDeshabilitada() {
        when(google.verify("ajeno")).thenReturn(new GoogleIdentityService.Identity("sub-ajeno", "ajeno@example.com"));
        assertThatThrownBy(() -> auth.identificarConGoogle("ajeno")).isInstanceOf(BadCredentialsException.class);

        UsuarioModel usuario = usuarios.findByEmail(email).orElseThrow();
        usuario.setEnabled(false);
        usuarios.save(usuario);
        assertThatThrownBy(() -> auth.identificarConGoogle("token")).isInstanceOf(AuthenticationException.class);
    }

    @Test
    void porCorreoMandaUnSoloEnlacePorMinutoYFunciona() {
        recuperacion.request(email);
        recuperacion.request(email);

        ArgumentCaptor<SimpleMailMessage> enviado = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(correo, times(1)).send(enviado.capture());
        String texto = enviado.getValue().getText();
        assertThat(texto).contains("https://erp.example.com/recuperar-contrasena?token=");
        recuperacion.reset(texto.replaceAll("(?s).*token=(\\S+).*", "$1"), "nueva12345");
        assertThat(auth.login(email, "nueva12345").accessToken()).isNotBlank();
    }

    @Test
    void siElCorreoFallaLoDiceYPermiteReintentar() {
        doThrow(new MailSendException("caido")).when(correo).send(any(SimpleMailMessage.class));
        assertThatThrownBy(() -> recuperacion.request(email))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("No se pudo enviar el correo");
        // El intento fallido no deja un token que bloquee el siguiente.
        assertThatThrownBy(() -> recuperacion.request(email)).isInstanceOf(ResponseStatusException.class);
        verify(correo, times(2)).send(any(SimpleMailMessage.class));
    }
}
