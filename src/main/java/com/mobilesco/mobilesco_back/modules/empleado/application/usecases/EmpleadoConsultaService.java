package com.mobilesco.mobilesco_back.modules.empleado.application.usecases;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mobilesco.mobilesco_back.modules.auth.domain.models.UsuarioModel;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.empleado.infrastructure.out.persistence.repositories.EmpleadoRepository;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ResourceNotFoundException;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

import lombok.RequiredArgsConstructor;

/**
 * Consulta de empleados para otros módulos (RH, nómina…), así no dependen
 * directamente de los repositorios de empleado ni de usuarios.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmpleadoConsultaService {

    private final EmpleadoRepository empleados;
    private final UsuarioRepository usuarios;

    public EmpleadoModel obtener(Long id) {
        return empleados.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Empleado no encontrado"));
    }

    /** Bloquea la fila del empleado hasta el fin de la transacción; serializa operaciones sobre la misma persona. */
    @Transactional
    public EmpleadoModel bloquear(Long id) {
        return empleados.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Empleado no encontrado"));
    }

    /** Empleado vinculado a la cuenta con ese correo. */
    public EmpleadoModel delUsuario(String email) {
        UsuarioModel usuario = usuarios.findOneByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
        if (usuario.getEmpleado() == null) {
            throw new ValidationException("Tu cuenta no está vinculada a un empleado");
        }
        return obtener(usuario.getEmpleado().getId());
    }

    public long contarActivos() {
        return empleados.countByActivo(true);
    }

    /** Todos los empleados con su área, ordenados por id. */
    public List<EmpleadoModel> listarTodos() {
        return empleados.findAll(Sort.by("id"));
    }
}
