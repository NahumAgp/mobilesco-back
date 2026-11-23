package com.mobilesco.mobilesco_back.modules.ordenproduccion.application.usecases;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import com.mobilesco.mobilesco_back.modules.areatrabajo.domain.models.AreaTrabajoModel;
import com.mobilesco.mobilesco_back.modules.auth.domain.models.UsuarioModel;
import com.mobilesco.mobilesco_back.modules.auth.infrastructure.out.persistence.repositories.UsuarioRepository;
import com.mobilesco.mobilesco_back.modules.empleado.domain.models.EmpleadoModel;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.domain.models.*;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.in.api.dtos.TrabajoAreaDTO;
import com.mobilesco.mobilesco_back.modules.ordenproduccion.infrastructure.out.persistence.repositories.*;
import com.mobilesco.mobilesco_back.modules.notificacion.application.usecases.NotificacionService;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@ExtendWith(MockitoExtension.class)
class TrabajoAreaServiceTest {
    @Mock UsuarioRepository usuarios;
    @Mock OrdenProduccionRepository ordenes;
    @Mock OrdenProduccionOperacionRepository operaciones;
    @Mock OrdenProduccionAvanceOperacionRepository avances;
    @Mock NotificacionService notificaciones;
    @InjectMocks TrabajoAreaService service;

    private OrdenProduccionOperacionModel preparar() {
        var area=new AreaTrabajoModel(); area.setId(1L); area.setNombre("Herrería"); area.setActivo(true);
        var empleado=EmpleadoModel.builder().areaTrabajo(area).activo(true).build();
        var usuario=new UsuarioModel(); usuario.setEmail("jefe@empresa.mx"); usuario.setEmpleado(empleado);
        lenient().when(usuarios.findByEmail("jefe@empresa.mx")).thenReturn(Optional.of(usuario));
        var orden=OrdenProduccionModel.builder().id(5L).folio("OP-5").estado(EstadoOrdenProduccion.LIBERADA)
                .creadoPor("plan").actualizadoPor("plan").build();
        var partida=OrdenProduccionDetalleModel.builder().id(7L).orden(orden).skuSnapshot("SILLA")
                .nombreSnapshot("Silla").cantidadPlaneada(new BigDecimal("10.000")).build();
        orden.getDetalles().add(partida);
        var anterior=OrdenProduccionOperacionModel.builder().id(10L).detalle(partida).secuencia(1)
                .estado(EstadoOperacionProduccion.EN_PROCESO).cantidadCompletada(new BigDecimal("4.000")).build();
        var actual=OrdenProduccionOperacionModel.builder().id(11L).detalle(partida).areaTrabajo(area)
                .areaNombreSnapshot("Herrería").nombreSnapshot("Soldar").centroTrabajoSnapshot("Mesa 1")
                .secuencia(2).repeticionesPlaneadas(10).estado(EstadoOperacionProduccion.PENDIENTE).cantidadCompletada(BigDecimal.ZERO).build();
        partida.getOperaciones().add(anterior); partida.getOperaciones().add(actual);
        lenient().when(ordenes.findByIdForUpdate(5L)).thenReturn(Optional.of(orden));
        lenient().when(operaciones.findById(11L)).thenReturn(Optional.of(actual));
        return actual;
    }

    @Test void noPermiteAdelantarMasPiezasQueLasRecibidas() {
        var actual=preparar();
        var solicitud=new TrabajoAreaDTO.AvanceSolicitud(UUID.randomUUID().toString(),new BigDecimal("5.000"),null);
        assertThatThrownBy(()->service.registrar(5L,11L,solicitud,"jefe@empresa.mx"))
                .isInstanceOf(ValidationException.class).hasMessageContaining("4.000");
        assertThat(actual.getCantidadCompletada()).isZero();
        verify(avances,never()).save(any());
    }

    @Test void reintentoNoDuplicaAvanceYConservaIdentidad() {
        var actual=preparar();
        String solicitudId=UUID.randomUUID().toString();
        var solicitud=new TrabajoAreaDTO.AvanceSolicitud(solicitudId,new BigDecimal("3.000"),"Lote A");
        when(avances.findBySolicitudId(solicitudId)).thenReturn(Optional.empty()).thenAnswer(i->{
            var evento=OrdenProduccionAvanceOperacionModel.builder().operacionOrden(actual)
                    .solicitudId(solicitudId).cantidad(new BigDecimal("3.000")).usuario("jefe@empresa.mx")
                    .observaciones("Lote A").build();
            return Optional.of(evento);
        });
        var primera=service.registrar(5L,11L,solicitud,"jefe@empresa.mx");
        var segunda=service.registrar(5L,11L,solicitud,"jefe@empresa.mx");
        assertThat(primera.cantidadCompletada()).isEqualByComparingTo("3.000");
        assertThat(segunda.cantidadCompletada()).isEqualByComparingTo("3.000");
        verify(avances,times(1)).save(any());
    }
}
