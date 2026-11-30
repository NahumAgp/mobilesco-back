package com.mobilesco.mobilesco_back.modules.rh.domain.enums;

/** Etapas del embudo de reclutamiento. CONTRATADA y DESCARTADA son finales. */
public enum EtapaCandidatura {
    NUEVA, REVISION, ENTREVISTA, OFERTA, CONTRATADA, DESCARTADA;

    public boolean esFinal() {
        return this == CONTRATADA || this == DESCARTADA;
    }
}
