package com.mobilesco.mobilesco_back.modules.auth.application.usecases;

import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.mobilesco.mobilesco_back.modules.auth.domain.models.EstadoInvitacionUsuario;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.InvitacionUsuarioModel;

/** La vigencia corre desde la ultima vez que se genero o renovo la invitacion. */
@Component
public class InvitacionVigencia {

    private final int dias;

    public InvitacionVigencia(@Value("${security.invitations.validity-days:7}") int dias) {
        this.dias = dias;
    }

    public int dias() {
        return dias;
    }

    public LocalDateTime venceEn(InvitacionUsuarioModel invitacion) {
        return invitacion.getCreatedAt().plusDays(dias);
    }

    public boolean vencida(InvitacionUsuarioModel invitacion) {
        return !venceEn(invitacion).isAfter(LocalDateTime.now());
    }

    public EstadoInvitacionUsuario estado(InvitacionUsuarioModel invitacion) {
        if (invitacion.isUsed()) return EstadoInvitacionUsuario.USED;
        return vencida(invitacion) ? EstadoInvitacionUsuario.EXPIRED : EstadoInvitacionUsuario.PENDING;
    }
}
