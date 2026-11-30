package com.mobilesco.mobilesco_back.modules.auth.application.usecases;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;

@Service
public class GoogleIdentityService {
    public record Identity(String subject, String email) {}

    private final String clientId;
    private final NimbusJwtDecoder decoder;

    public GoogleIdentityService(@Value("${security.google.client-id:}") String clientId) {
        this.clientId = clientId;
        this.decoder = clientId.isBlank() ? null : NimbusJwtDecoder
                .withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
        if (decoder != null) decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("https://accounts.google.com"));
    }

    public Identity verify(String idToken) {
        if (decoder == null) throw new BadCredentialsException("El acceso con Google no está configurado");
        try {
            Jwt jwt = decoder.decode(idToken);
            if (!jwt.getAudience().contains(clientId) || !Boolean.TRUE.equals(jwt.getClaim("email_verified"))) {
                throw new BadCredentialsException("Token de Google no válido");
            }
            String email = jwt.getClaimAsString("email");
            if (email == null || email.isBlank() || jwt.getSubject() == null || jwt.getSubject().isBlank()) {
                throw new BadCredentialsException("Identidad de Google incompleta");
            }
            return new Identity(jwt.getSubject(), email.trim().toLowerCase(java.util.Locale.ROOT));
        } catch (JwtException ex) {
            throw new BadCredentialsException("Token de Google no válido", ex);
        }
    }
}
