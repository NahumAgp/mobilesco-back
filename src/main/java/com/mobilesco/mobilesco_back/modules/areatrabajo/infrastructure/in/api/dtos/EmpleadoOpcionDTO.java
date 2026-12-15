package com.mobilesco.mobilesco_back.modules.areatrabajo.infrastructure.in.api.dtos;

import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;

/** Empleado activo para elegirlo en una lista: responsable de área o trabajador de un avance. */
public record EmpleadoOpcionDTO(Long id, String nombre, Long areaId, String area) {
    public static EmpleadoOpcionDTO de(EmpleadoModel empleado) {
        var area = empleado.getAreaTrabajo();
        return new EmpleadoOpcionDTO(empleado.getId(), nombreCompleto(empleado),
                area == null ? null : area.getId(), area == null ? null : area.getNombre());
    }

    public static String nombreCompleto(EmpleadoModel empleado) {
        if (empleado == null) return null;
        StringBuilder nombre = new StringBuilder(empleado.getNombre() == null ? "" : empleado.getNombre().trim());
        for (String apellido : new String[] { empleado.getApellidoPaterno(), empleado.getApellidoMaterno() })
            if (apellido != null && !apellido.isBlank()) nombre.append(' ').append(apellido.trim());
        return nombre.toString().trim();
    }
}
