package com.mobilesco.mobilesco_back.modules.auth.application.usecases;

import java.time.LocalDateTime;
import java.util.Locale;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;

import com.mobilesco.mobilesco_back.modules.auth.domain.models.EstadoCuentaUsuario;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.in.api.dtos.MeResponseDTO;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.NotFoundException;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.UsuarioModel;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.security.JwtService;

@Service
public class AuthService {

    public record TokenPair(String accessToken, String refreshToken) {}

    private final AuthenticationManager authenticationManager;
    private final UsuarioRepository userRepository;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AccesoService accesoService;
    private final GoogleIdentityService googleIdentityService;

    public AuthService(AuthenticationManager authenticationManager,
                       UsuarioRepository userRepository,
                       JwtService jwtService,
                       RefreshTokenService refreshTokenService,
                       AccesoService accesoService,
                       GoogleIdentityService googleIdentityService) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.accesoService = accesoService;
        this.googleIdentityService = googleIdentityService;
    }

    public TokenPair login(String email, String password) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, password)
        );

        UsuarioModel user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));

        validarCuentaActiva(user);

        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);

        String access = jwtService.generateAccessToken(user, accesoService.obtenerPermisosEfectivos(user));
        String refresh = refreshTokenService.issue(user);

        return new TokenPair(access, refresh);
    }

    public TokenPair loginGoogle(String idToken) {
        GoogleIdentityService.Identity identity = googleIdentityService.verify(idToken);
        UsuarioModel user = userRepository.findByGoogleSubject(identity.subject())
                .or(() -> userRepository.findByEmail(identity.email()))
                .filter(existente -> !accesoService.esperaInvitacion(existente))
                .orElseGet(() -> activarInvitacion(identity));
        validarIdentidadGoogle(user, identity);
        user.setGoogleSubject(identity.subject());
        user.setLastLoginAt(LocalDateTime.now());
        userRepository.save(user);
        return new TokenPair(jwtService.generateAccessToken(user, accesoService.obtenerPermisosEfectivos(user)),
                refreshTokenService.issue(user));
    }

    /** Cuenta existente y activa que corresponde a esa identidad. No activa invitaciones ni inicia sesion. */
    public UsuarioModel identificarConGoogle(String idToken) {
        GoogleIdentityService.Identity identity = googleIdentityService.verify(idToken);
        UsuarioModel user = userRepository.findByGoogleSubject(identity.subject())
                .or(() -> userRepository.findByEmail(identity.email()))
                .filter(existente -> !accesoService.esperaInvitacion(existente))
                .orElseThrow(() -> new org.springframework.security.authentication.BadCredentialsException(
                        "No hay una cuenta con el correo " + identity.email() + ". Si te invitaron, entra con Google desde el inicio de sesión."));
        validarIdentidadGoogle(user, identity);
        return user;
    }

    private void validarIdentidadGoogle(UsuarioModel user, GoogleIdentityService.Identity identity) {
        validarCuentaActiva(user);
        if (user.getEmpleado() != null && !Boolean.TRUE.equals(user.getEmpleado().getActivo())) {
            throw new DisabledException("Empleado inactivo");
        }
        if (!user.getEmail().equalsIgnoreCase(identity.email())) {
            throw new org.springframework.security.authentication.BadCredentialsException("La identidad de Google no coincide");
        }
        if (user.getGoogleSubject() != null && !user.getGoogleSubject().equals(identity.subject())) {
            throw new org.springframework.security.authentication.BadCredentialsException("La cuenta ya está vinculada con otra identidad de Google");
        }
    }

    private UsuarioModel activarInvitacion(GoogleIdentityService.Identity identity) {
        accesoService.activarConGoogle(identity);
        // Se vuelve a leer con roles y permisos cargados: la transaccion que creo la cuenta ya cerro.
        return userRepository.findByEmail(identity.email())
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));
    }

    public TokenPair refresh(String refreshToken) {
        RefreshTokenService.RotationResult result = refreshTokenService.rotate(refreshToken);

        UsuarioModel user = userRepository.findOneWithAccessById(result.userId()).orElse(null);
        if (user == null) {
            refreshTokenService.revoke(result.newRefreshToken());
            throw new NotFoundException("Usuario no encontrado");
        }
        try {
            validarCuentaActiva(user);
        } catch (AuthenticationException ex) {
            // La rotacion ya creo un sucesor; lo revocamos antes de rechazar la cuenta.
            refreshTokenService.revoke(result.newRefreshToken());
            throw ex;
        }

        String newAccess = jwtService.generateAccessToken(user, accesoService.obtenerPermisosEfectivos(user));

        return new TokenPair(newAccess, result.newRefreshToken());
    }

    private void validarCuentaActiva(UsuarioModel user) {
        if (!user.isEnabled()) {
            throw new DisabledException("Cuenta deshabilitada");
        }
        if (user.isLocked() || user.getEstadoCuenta() != EstadoCuentaUsuario.ACTIVE) {
            throw new LockedException("Cuenta bloqueada o no activa");
        }
        if (user.getEmpleado() != null && !Boolean.TRUE.equals(user.getEmpleado().getActivo())) {
            throw new DisabledException("Empleado inactivo");
        }
    }

    public void logout(String refreshToken) {
        refreshTokenService.revoke(refreshToken);
    }

    public MeResponseDTO me(String email) {
        UsuarioModel usuario = userRepository.findOneByEmail(email)
                .orElseThrow(() -> new NotFoundException("Usuario no encontrado"));

        MeResponseDTO dto = new MeResponseDTO();
        dto.setIdUsuario(usuario.getId());
        dto.setCorreo(usuario.getEmail());
        dto.setRoles(
                usuario.getRoles().stream()
                        .map(r -> r.getName())
                        .toList()
        );
        dto.setPermisos(accesoService.obtenerPermisosEfectivos(usuario).stream().sorted().toList());

        if (usuario.getEmpleado() != null) {
            var emp = usuario.getEmpleado();
            dto.setIdEmpleado(emp.getId());
            dto.setNombre(emp.getNombre());
            dto.setApellidoPaterno(emp.getApellidoPaterno());
            dto.setApellidoMaterno(emp.getApellidoMaterno());
            dto.setTelefono(emp.getTelefono());
            dto.setFotoUrl(emp.getFotoUrl());
        }

        return dto;
    }
}
