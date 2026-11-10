package com.mobilesco.mobilesco_back.modules.compra.application.usecases;

import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.auth.domain.models.UsuarioModel;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CompraAutorNombreService {

    private final UsuarioRepository usuarioRepository;

    @Transactional(readOnly = true)
    public String resolver(String correo) {
        if (correo == null || correo.isBlank()) return null;
        return usuarioRepository.findOneByEmail(correo.trim())
                .map(this::nombreCompleto)
                .filter(nombre -> !nombre.isBlank())
                .orElse(null);
    }

    private String nombreCompleto(UsuarioModel usuario) {
        if (usuario.getEmpleado() != null) {
            var empleado = usuario.getEmpleado();
            return juntar(empleado.getNombre(), empleado.getApellidoPaterno(), empleado.getApellidoMaterno());
        }
        if (usuario.getInvitacion() != null) {
            var invitacion = usuario.getInvitacion();
            return juntar(invitacion.getNombre(), invitacion.getApellidoPaterno(), invitacion.getApellidoMaterno());
        }
        return "";
    }

    private String juntar(String... partes) {
        return Stream.of(partes)
                .filter(parte -> parte != null && !parte.isBlank())
                .map(String::trim)
                .reduce((primera, siguiente) -> primera + " " + siguiente)
                .orElse("");
    }
}
