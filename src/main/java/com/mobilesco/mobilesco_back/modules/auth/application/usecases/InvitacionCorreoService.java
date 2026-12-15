package com.mobilesco.mobilesco_back.modules.auth.application.usecases;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import com.mobilesco.mobilesco_back.modules.auth.infrastructure.in.api.dtos.InvitacionUsuarioResponseDTO;

/** Manda la invitacion por correo. Si falla, la invitacion sigue valiendo y se comparte el enlace a mano. */
@Service
public class InvitacionCorreoService {

    private static final Logger log = LoggerFactory.getLogger(InvitacionCorreoService.class);

    private final JavaMailSender mail;
    private final InvitacionVigencia vigencia;
    private final String baseUrl;
    private final String sender;
    private final String smtpHost;

    public InvitacionCorreoService(
            ObjectProvider<JavaMailSender> mailProvider,
            InvitacionVigencia vigencia,
            @Value("${security.password-reset.base-url:}") String baseUrl,
            @Value("${security.password-reset.from:}") String sender,
            @Value("${spring.mail.host:}") String smtpHost) {
        this.mail = mailProvider.getIfAvailable();
        this.vigencia = vigencia;
        this.baseUrl = baseUrl;
        this.sender = sender;
        this.smtpHost = smtpHost;
    }

    /** Se llama fuera de la transaccion que guarda la invitacion, para no retenerla mientras responde el SMTP. */
    public InvitacionUsuarioResponseDTO enviar(InvitacionUsuarioResponseDTO invitacion) {
        invitacion.setCorreoEnviado(intentarEnvio(invitacion));
        return invitacion;
    }

    private boolean intentarEnvio(InvitacionUsuarioResponseDTO invitacion) {
        if (mail == null || smtpHost.isBlank() || baseUrl.isBlank() || sender.isBlank()) return false;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(sender);
        message.setTo(invitacion.getEmail());
        message.setSubject("Invitación a Mobilesco ERP");
        message.setText("Hola " + invitacion.getNombre() + ":\n\n"
                + "Te invitaron a usar Mobilesco ERP. Abre este enlace para activar tu cuenta con Google"
                + " o con una contraseña:\n"
                + baseUrl.replaceAll("/+$", "") + "/registro?token=" + invitacion.getToken()
                + "\n\nEl enlace vale por " + vigencia.dias() + " días y solo funciona con este correo."
                + "\nSi no esperabas esta invitación, ignora este mensaje.");
        try {
            mail.send(message);
            return true;
        } catch (MailException ex) {
            log.warn("No se pudo enviar el correo de la invitacion {}: {}", invitacion.getId(), ex.getMessage());
            return false;
        }
    }
}
