package com.mobilesco.mobilesco_back.modules.rh.application.usecases;

import static com.mobilesco.mobilesco_back.modules.rh.application.usecases.RhTexto.limpio;

import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhFeriado;
import com.mobilesco.mobilesco_back.modules.rh.domain.models.RhTipoAusencia;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.in.api.dtos.RhRequests;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhAusenciaRepository;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhFeriadoRepository;
import com.mobilesco.mobilesco_back.modules.rh.infrastructure.out.persistence.repositories.RhTipoAusenciaRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;

/** Configuración de tiempo libre: tipos de ausencia y feriados. */
@Service
@RequiredArgsConstructor
@Transactional
public class CatalogoAusenciaService {
    private final RhTipoAusenciaRepository tipos;
    private final RhFeriadoRepository feriados;
    private final RhAusenciaRepository ausencias;

    @Transactional(readOnly = true)
    public List<RhTipoAusencia> tipos() {
        return tipos.findAllByOrderByIdAsc();
    }

    @Transactional(readOnly = true)
    public List<RhTipoAusencia> tiposActivos() {
        return tipos.findByActivoTrueOrderByIdAsc();
    }

    /** Tipo activo, para registrar nuevas solicitudes o asignaciones. */
    @Transactional(readOnly = true)
    public RhTipoAusencia tipoActivo(Long id) {
        return tipos.findById(id).filter(RhTipoAusencia::isActivo)
                .orElseThrow(() -> new ValidationException("Tipo de ausencia no disponible"));
    }

    /** Tipo en cualquier estado, para resolver solicitudes ya registradas. */
    @Transactional(readOnly = true)
    public RhTipoAusencia tipo(Long id) {
        return tipos.findById(id).orElseThrow(() -> new ResourceNotFoundException("Tipo de ausencia no encontrado"));
    }

    public RhTipoAusencia crearTipo(RhRequests.TipoAusencia dto) {
        if (tipos.existsByCodigoIgnoreCase(dto.codigo().trim())) throw new ValidationException("El código de ausencia ya existe");
        return guardarTipo(new RhTipoAusencia(), dto);
    }

    public RhTipoAusencia actualizarTipo(Long id, RhRequests.TipoAusencia dto) {
        RhTipoAusencia tipo = tipo(id);
        if (!tipo.getCodigo().equalsIgnoreCase(dto.codigo().trim())) throw new ValidationException("No se puede cambiar el código de un tipo existente");
        boolean cambiaCalculo = tipo.isRequiereSaldo() != dto.requiereSaldo() || tipo.isDiasNaturales() != dto.diasNaturales();
        if (cambiaCalculo && ausencias.existsByTipoId(id)) {
            throw new ValidationException("No se puede cambiar el cálculo de un tipo con solicitudes registradas");
        }
        return guardarTipo(tipo, dto);
    }

    private RhTipoAusencia guardarTipo(RhTipoAusencia tipo, RhRequests.TipoAusencia dto) {
        tipo.setCodigo(dto.codigo().trim().toUpperCase(Locale.ROOT));
        tipo.setNombre(dto.nombre().trim());
        tipo.setRequiereSaldo(dto.requiereSaldo());
        tipo.setDiasNaturales(dto.diasNaturales());
        tipo.setPagada(dto.pagada());
        tipo.setActivo(dto.activo());
        return tipos.save(tipo);
    }

    @Transactional(readOnly = true)
    public List<RhFeriado> feriados() {
        return feriados.findAllByOrderByFechaAsc();
    }

    public RhFeriado crearFeriado(RhRequests.Feriado dto) {
        if (feriados.existsByFecha(dto.fecha())) throw new ValidationException("Ya existe un feriado en esa fecha");
        RhFeriado f = new RhFeriado();
        f.setFecha(dto.fecha());
        f.setNombre(limpio(dto.nombre()));
        return feriados.save(f);
    }
}
