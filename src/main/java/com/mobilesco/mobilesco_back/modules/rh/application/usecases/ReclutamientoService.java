package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import static com.mobilesco.mobilesco_back.modules.rh.application.usecases.RhTexto.limpio;

import java.time.LocalDate;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.areatrabajo.infrastructure.out.persistence.repositories.AreaTrabajoRepository;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EstadoVacante;
import com.mobilesco.mobilesco_back.modules.rh.domain.enums.EtapaCandidatura;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhCandidatura;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhVacante;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhCandidaturaRepository;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhVacanteRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;

/** Vacantes y su embudo de candidaturas. Contratar no crea empleado ni cuenta automáticamente. */
@Service
@RequiredArgsConstructor
@Transactional
public class ReclutamientoService {
    private final AreaTrabajoRepository areas;
    private final RhVacanteRepository vacantes;
    private final RhCandidaturaRepository candidaturas;

    @Transactional(readOnly = true)
    public List<RhVacante> vacantes() {
        return vacantes.findAllByOrderByIdAsc();
    }

    public RhVacante crearVacante(RhRequests.Vacante dto) {
        if (dto.areaTrabajoId() != null && !areas.existsById(dto.areaTrabajoId())) throw new ValidationException("Área de trabajo no encontrada");
        RhVacante v = new RhVacante();
        v.setTitulo(limpio(dto.titulo()));
        v.setAreaTrabajoId(dto.areaTrabajoId());
        v.setDescripcion(limpio(dto.descripcion()));
        v.setEstado(EstadoVacante.ABIERTA);
        v.setFechaApertura(LocalDate.now());
        return vacantes.save(v);
    }

    public RhVacante cerrarVacante(Long id) {
        RhVacante v = vacante(id);
        if (v.getEstado() != EstadoVacante.ABIERTA) throw new ValidationException("La vacante ya está cerrada");
        v.setEstado(EstadoVacante.CERRADA);
        v.setFechaCierre(LocalDate.now());
        return vacantes.save(v);
    }

    @Transactional(readOnly = true)
    public List<RhCandidatura> candidaturas(Long vacanteId) {
        if (!vacantes.existsById(vacanteId)) throw new ResourceNotFoundException("Vacante no encontrada");
        return candidaturas.findByVacanteIdOrderByFechaRegistroDesc(vacanteId);
    }

    public RhCandidatura postular(Long vacanteId, RhRequests.Candidatura dto) {
        if (vacante(vacanteId).getEstado() != EstadoVacante.ABIERTA) throw new ValidationException("La vacante está cerrada");
        RhCandidatura c = new RhCandidatura();
        c.setVacanteId(vacanteId);
        c.setNombre(limpio(dto.nombre()));
        c.setEmail(limpio(dto.email()));
        c.setTelefono(limpio(dto.telefono()));
        c.setNotas(limpio(dto.notas()));
        c.setEtapa(EtapaCandidatura.NUEVA);
        return candidaturas.save(c);
    }

    public RhCandidatura moverCandidatura(Long id, String etapa) {
        RhCandidatura c = candidaturas.findById(id).orElseThrow(() -> new ResourceNotFoundException("Candidatura no encontrada"));
        if (vacante(c.getVacanteId()).getEstado() != EstadoVacante.ABIERTA || c.getEtapa().esFinal()) {
            throw new ValidationException("La candidatura ya no admite cambios");
        }
        EtapaCandidatura destino = RhTexto.aEnum(etapa, EtapaCandidatura::valueOf, "Etapa inválida");
        if (destino == EtapaCandidatura.NUEVA) throw new ValidationException("Etapa inválida");
        c.setEtapa(destino);
        return candidaturas.save(c);
    }

    private RhVacante vacante(Long id) {
        return vacantes.findById(id).orElseThrow(() -> new ResourceNotFoundException("Vacante no encontrada"));
    }
}
