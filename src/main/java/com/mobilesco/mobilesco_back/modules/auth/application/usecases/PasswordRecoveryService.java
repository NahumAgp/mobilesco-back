package com.mobilesco.mobilesco_back.modules.auth.application.usecases;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.PasswordResetTokenModel;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.UsuarioModel;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.PasswordResetTokenRepository;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.RefreshTokenRepository;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.security.TokenHash;

@Service
public class PasswordRecoveryService {
    private static final Logger log = LoggerFactory.getLogger(PasswordRecoveryService.class);
    private static final int VIGENCIA_MINUTOS = 30;

    private final UsuarioRepository users;
    private final PasswordResetTokenRepository tokens;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final JavaMailSender mail;
    private final String baseUrl;
    private final String sender;
    private final String smtpHost;

    public PasswordRecoveryService(UsuarioRepository users, PasswordResetTokenRepository tokens,
            RefreshTokenRepository refreshTokens, PasswordEncoder encoder,
            ObjectProvider<JavaMailSender> mailProvider,
            @Value("${security.password-reset.base-url:}") String baseUrl,
            @Value("${security.password-reset.from:}") String sender,
            @Value("${spring.mail.host:}") String smtpHost) {
        this.users = users; this.tokens = tokens; this.refreshTokens = refreshTokens;
        this.encoder = encoder; this.mail = mailProvider.getIfAvailable();
        this.baseUrl = baseUrl; this.sender = sender; this.smtpHost = smtpHost;
    }

    @Transactional
    public void request(String email) {
        if (mail == null || smtpHost.isBlank() || baseUrl.isBlank() || sender.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Recuperación por correo no configurada");
        }
        users.findByEmail(email.trim().toLowerCase(Locale.ROOT)).ifPresent(user -> {
            if (!user.isEnabled() || user.isLocked() || user.getEmpleado() != null && !Boolean.TRUE.equals(user.getEmpleado().getActivo())) return;
            // Un enlace por minuto: evita que alguien llene el buzon de otra persona.
            LocalDateTime recien = LocalDateTime.now().plusMinutes(VIGENCIA_MINUTOS - 1);
            if (tokens.findByUserAndUsedAtIsNull(user).stream().anyMatch(t -> t.getExpiresAt().isAfter(recien))) return;
            String raw = emitirToken(user);
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(sender);
            message.setTo(user.getEmail());
            message.setSubject("Recuperación de contraseña de Mobilesco");
            message.setText("Para cambiar tu contraseña, abre este enlace (válido por 30 minutos):\n"
                    + baseUrl.replaceAll("/+$", "") + "/recuperar-contrasena?token=" + raw
                    + "\nSi no solicitaste el cambio, ignora este mensaje.");
            try {
                mail.send(message);
            } catch (MailException ex) {
                log.warn("No se pudo enviar el correo de recuperacion: {}", ex.getMessage());
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                        "No se pudo enviar el correo. Intenta más tarde o verifica tu cuenta con Google.");
            }
        });
    }

    /** Solo para quien ya demostro que la cuenta es suya; el token en claro no se guarda. */
    @Transactional
    public String emitirToken(UsuarioModel user) {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        PasswordResetTokenModel token = new PasswordResetTokenModel();
        token.setUser(user);
        token.setTokenHash(TokenHash.sha256Hex(raw));
        token.setExpiresAt(LocalDateTime.now().plusMinutes(VIGENCIA_MINUTOS));
        tokens.save(token);
        return raw;
    }

    @Transactional
    public void reset(String rawToken, String password) {
        PasswordResetTokenModel token = tokens.findByTokenHash(TokenHash.sha256Hex(rawToken))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enlace inválido o vencido"));
        if (token.getUsedAt() != null || !token.getExpiresAt().isAfter(LocalDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Enlace inválido o vencido");
        }
        var user = token.getUser();
        if (!user.isEnabled() || user.isLocked()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cuenta sin acceso");
        }
        user.setPasswordHash(encoder.encode(password));
        users.save(user);
        tokens.findByUserAndUsedAtIsNull(user).forEach(pending -> {
            pending.setUsedAt(LocalDateTime.now());
            tokens.save(pending);
        });
        refreshTokens.findByUser(user).forEach(refresh -> {
            if (refresh.getRevokedAt() == null) {
                refresh.setRevokedAt(LocalDateTime.now());
                refreshTokens.save(refresh);
            }
        });
    }
}
