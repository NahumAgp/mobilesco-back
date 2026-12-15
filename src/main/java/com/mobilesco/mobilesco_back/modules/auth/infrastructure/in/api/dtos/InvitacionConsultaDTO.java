package com.mobilesco.mobilesco_back.modules.auth.infrastructure.in.api.dtos;

import com.mobilesco.mobilesco_back.modules.auth.domain.models.EstadoInvitacionUsuario;

/** Lo minimo que ve quien abre el enlace de una invitacion. */
public record InvitacionConsultaDTO(String email, String nombre, EstadoInvitacionUsuario estado) {}
