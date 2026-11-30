package com.mobilesco.mobilesco_back.modules.empleado.infrastructure.in.api.dtos;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Email;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EmpleadoCreateDTO {

    // IDENTIDAD

    @NotBlank(message = "El nombre es obligatorio")
    private String nombre;

    @NotBlank(message = "El apellido paterno es obligatorio")
    private String apellidoPaterno;

    private String apellidoMaterno;

    // CONTACTO

    @Pattern(
        regexp = "^$|^[0-9]{10}$",
        message = "El teléfono debe contener exactamente 10 dígitos numéricos"
    )
    private String telefono;

    // INFORMACION PERSONAL

    /**
     * Usamos String por simplicidad.
     * Luego lo convertimos a LocalDate en el servicio.
     *
     * Formato esperado:
     *  YYYY-MM-DD
     */
    private String fechaNacimiento;

    private Long areaId;

    // Contacto del empleado; no crea una cuenta de acceso.
    @Email
    private String email;

}
