package com.mobilesco.mobilesco_back.modules.almacen.application.usecases;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.mobilesco.mobilesco_back.modules.almacen.domain.models.AlmacenAnaquelModel;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.in.api.dtos.AnaquelAcomodoDTO;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.out.persistence.repositories.AlmacenAnaquelRepository;
import com.mobilesco.mobilesco_back.modules.almacen.infrastructure.out.persistence.repositories.AlmacenRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.BadRequestException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.NotFoundException;

import lombok.RequiredArgsConstructor;

/** Acomodo fisico de los anaqueles en el mapa del almacen. No cambia la ubicacion de los insumos. */
@Service
@RequiredArgsConstructor
public class AcomodoAlmacenService {

    private final AlmacenRepository almacenRepository;
    private final AlmacenAnaquelRepository anaquelRepository;

    @Transactional(readOnly = true)
    public List<AnaquelAcomodoDTO> obtener(Long almacenId) {
        if (!almacenRepository.existsById(almacenId)) {
            throw new NotFoundException("Almacén no encontrado");
        }
        return leer(almacenId);
    }

    /** Reemplaza el acomodo completo; el almacen se bloquea para que dos guardados no se mezclen. */
    @Transactional
    public List<AnaquelAcomodoDTO> guardar(Long almacenId, List<AnaquelAcomodoDTO> anaqueles) {
        almacenRepository.bloquear(almacenId)
                .orElseThrow(() -> new NotFoundException("Almacén no encontrado"));
        List<AlmacenAnaquelModel> nuevos = new ArrayList<>();
        Set<String> vistos = new HashSet<>();
        for (AnaquelAcomodoDTO dto : anaqueles) {
            String anaquel = limpiar(dto.anaquel()).toUpperCase(Locale.ROOT);
            if (!vistos.add(anaquel)) {
                throw new BadRequestException("El anaquel " + anaquel + " está repetido en el acomodo");
            }
            String zona = StringUtils.hasText(dto.zona()) ? limpiar(dto.zona()) : null;
            nuevos.add(new AlmacenAnaquelModel(null, almacenId, nuevos.size(), anaquel, zona));
        }
        anaquelRepository.borrarDelAlmacen(almacenId);
        anaquelRepository.saveAllAndFlush(nuevos);
        return leer(almacenId);
    }

    private List<AnaquelAcomodoDTO> leer(Long almacenId) {
        return anaquelRepository.findByAlmacenIdOrderByPosicionAsc(almacenId).stream()
                .map(a -> new AnaquelAcomodoDTO(a.getAnaquel(), a.getZona()))
                .toList();
    }

    private static String limpiar(String texto) {
        return texto.trim().replaceAll("\\s+", " ");
    }
}
