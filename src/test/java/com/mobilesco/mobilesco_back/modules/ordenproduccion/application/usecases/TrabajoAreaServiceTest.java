package com.mobilesco.mobilesco_back.modules.ordenproduccion.application.usecases;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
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
import com.mobilesco.mobilesco_back.modules.empleado.infrastructure.out.persistence.repositories.EmpleadoRepository;
import com.mobilesco.mobilesco_back.modules.areatrabajo.infrastructure.out.persistence.repositories.AreaTrabajoRepository;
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
    @Mock AreaTrabajoRepository areasRepo;
    @Mock EmpleadoRepository empleados;
    @InjectMocks TrabajoAreaService service;

    private final EmpleadoModel soldador=EmpleadoModel.builder().id(30L).nombre("Luis").apellidoPaterno("Pérez").activo(true).build();

    private OrdenProduccionOperacionModel preparar() {
        var area=new AreaTrabajoModel(); area.setId(1L); area.setNombre("Herrería"); area.setActivo(true);
        var empleado=EmpleadoModel.builder().id(20L).areaTrabajo(area).activo(true).build();
        lenient().when(empleados.findById(30L)).thenReturn(Optional.of(soldador));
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
        lenient().when(operaciones.findOrdenIds(any())).thenReturn(java.util.List.of(5L));
        lenient().when(operaciones.findByOrdenForUpdate(5L)).thenAnswer(i->partida.getOperaciones());
        return actual;
    }

    private TrabajoAreaDTO.Registro registro(Object... operacionYCantidad) {
        var avances=new java.util.ArrayList<TrabajoAreaDTO.Cantidad>();
        for(int i=0;i<operacionYCantidad.length;i+=2)
            avances.add(new TrabajoAreaDTO.Cantidad((Long)operacionYCantidad[i],new BigDecimal((String)operacionYCantidad[i+1])));
        return new TrabajoAreaDTO.Registro(UUID.randomUUID().toString(),null,30L,avances);
    }

    private OrdenProduccionOperacionModel agregarPaso(OrdenProduccionOperacionModel actual,AreaTrabajoModel area) {
        var siguiente=OrdenProduccionOperacionModel.builder().id(12L).detalle(actual.getDetalle()).areaTrabajo(area)
                .nombreSnapshot("Pintar").secuencia(3).repeticionesPlaneadas(10).estado(EstadoOperacionProduccion.PENDIENTE)
                .cantidadCompletada(BigDecimal.ZERO).build();
        actual.getDetalle().getOperaciones().add(siguiente);
        return siguiente;
    }

    @Test void noPermiteAdelantarMasPiezasQueLasRecibidas() {
        var actual=preparar();
        assertThatThrownBy(()->service.registrar(registro(11L,"5"),"jefe@empresa.mx",false))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Soldar").hasMessageContaining("registrar 4 ");
        assertThat(actual.getCantidadCompletada()).isZero();
        verify(avances,never()).save(any());
    }

    @Test void registraVariosPasosEnCadenaAunqueLleguenDesordenados() {
        var actual=preparar();
        var siguiente=agregarPaso(actual,actual.getAreaTrabajo());

        service.registrar(registro(12L,"2",11L,"4"),"jefe@empresa.mx",false);

        assertThat(actual.getCantidadCompletada()).isEqualByComparingTo("4");
        assertThat(siguiente.getCantidadCompletada()).isEqualByComparingTo("2");
        assertThatThrownBy(()->service.registrar(registro(12L,"3"),"jefe@empresa.mx",false))
                .hasMessageContaining("Pintar").hasMessageContaining("registrar 2 ");
    }

    @Test void reintentoNoDuplicaAvance() {
        var actual=preparar();
        var guardados=new java.util.HashMap<String,OrdenProduccionAvanceOperacionModel>();
        when(avances.save(any())).thenAnswer(i->{ OrdenProduccionAvanceOperacionModel a=i.getArgument(0); guardados.put(a.getSolicitudId(),a); return a; });
        when(avances.findBySolicitudId(any())).thenAnswer(i->Optional.ofNullable(guardados.get(i.getArgument(0))));
        var solicitud=registro(11L,"3");
        service.registrar(solicitud,"jefe@empresa.mx",false);
        service.registrar(solicitud,"jefe@empresa.mx",false);
        assertThat(actual.getCantidadCompletada()).isEqualByComparingTo("3");
        verify(avances,times(1)).save(any());
    }

    @Test void avisaALaSiguienteAreaCuandoRecibePiezas() {
        var actual=preparar();
        var pintura=new AreaTrabajoModel(); pintura.setId(2L); pintura.setNombre("Pintura"); pintura.setActivo(true);
        agregarPaso(actual,pintura);
        var pintor=new UsuarioModel();
        when(usuarios.findActivosPorArea(2L)).thenReturn(java.util.List.of(pintor));

        service.registrar(registro(11L,"1"),"jefe@empresa.mx",false);

        verify(notificaciones).notificarUsuarioSiNoExiste(eq(pintor),any(),contains("Pintar"),any(),any(),any(),eq(5L),any());
    }

    @Test void soloQuienSupervisaRegistraEnOtraArea() {
        var actual=preparar();
        var otra=new AreaTrabajoModel(); otra.setId(9L); otra.setActivo(true);
        actual.setAreaTrabajo(otra);
        assertThatThrownBy(()->service.registrar(registro(11L,"1"),"jefe@empresa.mx",false)).hasMessageContaining("no pertenece");
        assertThat(service.registrar(registro(11L,"1"),"supervisor@empresa.mx",true)).singleElement()
                .satisfies(t->assertThat(t.cantidadCompletada()).isEqualByComparingTo("1"));
    }

    @Test void conResponsableSoloElRegistraLosAvancesDelArea() {
        var actual=preparar();
        var jefe=EmpleadoModel.builder().id(21L).activo(true).build();
        actual.getAreaTrabajo().setResponsable(jefe);

        assertThatThrownBy(()->service.registrar(registro(11L,"1"),"jefe@empresa.mx",false))
                .isInstanceOf(ValidationException.class).hasMessageContaining("Sólo el responsable de Herrería");
        when(operaciones.findTrabajoActivo(eq(false),eq(java.util.Set.of(1L)),any())).thenReturn(java.util.List.of(actual));
        assertThat(service.listar("jefe@empresa.mx",false)).singleElement()
                .satisfies(t->{ assertThat(t.propia()).isTrue(); assertThat(t.registrable()).isFalse(); });
        verify(avances,never()).save(any());
    }

    @Test void elResponsableVeYRegistraElAreaASuCargoAunqueSeaDeOtra() {
        var actual=preparar();
        var otra=new AreaTrabajoModel(); otra.setId(9L); otra.setNombre("Pintura"); otra.setActivo(true);
        actual.setAreaTrabajo(otra); actual.setAreaNombreSnapshot("Pintura");
        when(areasRepo.findACargoDe(20L)).thenReturn(java.util.List.of(otra));
        when(operaciones.findTrabajoActivo(eq(false),eq(java.util.Set.of(1L,9L)),any())).thenReturn(java.util.List.of(actual));

        assertThat(service.listar("jefe@empresa.mx",false)).singleElement()
                .satisfies(t->{ assertThat(t.propia()).isTrue(); assertThat(t.registrable()).isTrue(); });
        assertThat(service.registrar(registro(11L,"1"),"jefe@empresa.mx",false)).singleElement()
                .satisfies(t->assertThat(t.cantidadCompletada()).isEqualByComparingTo("1"));
    }

    @Test void guardaQuienHizoLasPiezasYQuienLasCapturo() {
        preparar();
        var guardado=ArgumentCaptor.forClass(OrdenProduccionAvanceOperacionModel.class);

        service.registrar(registro(11L,"2"),"jefe@empresa.mx",false);

        verify(avances).save(guardado.capture());
        assertThat(guardado.getValue().getEmpleado()).isSameAs(soldador);
        assertThat(guardado.getValue().getUsuario()).isEqualTo("jefe@empresa.mx");
    }

    @Test void noAceptaUnTrabajadorDadoDeBaja() {
        preparar();
        soldador.setActivo(false);
        assertThatThrownBy(()->service.registrar(registro(11L,"1"),"jefe@empresa.mx",false))
                .hasMessageContaining("trabajador activo");
    }
}
