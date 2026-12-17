package com.mobilesco.mobilesco_back.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class PermissionEnforcementFilterTest {

    private final PermissionEnforcementFilter filter = new PermissionEnforcementFilter();

    @AfterEach
    void limpiarContexto() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void unaAccionSinVistaEsRechazada() throws Exception {
        autenticar("ACTION_INVENTORY_CREATE");
        MockHttpServletResponse response = ejecutar("POST", "/api/v1/insumos");
        assertEquals(403, response.getStatus());
    }

    @Test
    void laVistaSinAccionSoloPermiteLectura() throws Exception {
        autenticar("VIEW_INVENTORY");
        assertEquals(200, ejecutar("GET", "/api/v1/insumos").getStatus());
        assertEquals(403, ejecutar("POST", "/api/v1/insumos").getStatus());
    }

    @Test
    void vistaYAccionPermitenLaOperacion() throws Exception {
        autenticar("VIEW_INVENTORY", "ACTION_INVENTORY_CREATE");
        assertEquals(200, ejecutar("POST", "/api/v1/insumos").getStatus());
    }

    @Test
    void ponerOQuitarFotoDeColorEsEditarlo() throws Exception {
        autenticar("VIEW_COLORS", "ACTION_COLORS_CREATE", "ACTION_COLORS_DELETE");
        assertEquals(403, ejecutar("POST", "/api/v1/colores/7/imagen").getStatus());
        assertEquals(403, ejecutar("DELETE", "/api/v1/colores/7/imagen").getStatus());

        autenticar("VIEW_COLORS", "ACTION_COLORS_EDIT");
        assertEquals(200, ejecutar("POST", "/api/v1/colores/7/imagen").getStatus());
        assertEquals(200, ejecutar("DELETE", "/api/v1/colores/7/imagen").getStatus());
        assertEquals(200, ejecutar("POST", "/api/v1/colores/7/materiales/3/imagen").getStatus());

        autenticar("VIEW_COLORS", "ACTION_COLORS_CREATE");
        assertEquals(403, ejecutar("POST", "/api/v1/colores/7/materiales/3/imagen").getStatus());
    }

    @Test
    void direccionGeneralPuedeEjecutarAccionesSinPermisosGranulares() throws Exception {
        autenticar("ROLE_DIRECTOR_GENERAL");
        assertEquals(200, ejecutar("POST", "/api/v1/insumos").getStatus());
        assertEquals(200, ejecutar("POST", "/api/v1/insumos/7/ajustar-stock").getStatus());
        assertEquals(200, ejecutar("POST", "/api/v1/insumos/conjuntos").getStatus());
    }

    @Test
    void abastecimientoAsistidoUsaPermisosPropios() throws Exception {
        autenticar("VIEW_PURCHASES", "ACTION_PURCHASES_CREATE");
        assertEquals(403, ejecutar("GET", "/api/v1/abastecimiento/sugerencias").getStatus());
        assertEquals(403, ejecutar("POST", "/api/v1/abastecimiento/compras-borrador").getStatus());

        autenticar("VIEW_ASSISTED_PROCUREMENT");
        assertEquals(200, ejecutar("GET", "/api/v1/abastecimiento/sugerencias").getStatus());
        assertEquals(403, ejecutar("POST", "/api/v1/abastecimiento/compras-borrador").getStatus());

        autenticar("VIEW_ASSISTED_PROCUREMENT", "ACTION_ASSISTED_PROCUREMENT_DRAFTS");
        assertEquals(200, ejecutar("POST", "/api/v1/abastecimiento/compras-borrador").getStatus());
    }

    @Test
    void conjuntosDeInsumosUsanPermisosPropios() throws Exception {
        autenticar("VIEW_INVENTORY", "ACTION_INVENTORY_CREATE", "ACTION_INVENTORY_EDIT");
        assertEquals(403, ejecutar("GET", "/api/v1/insumos/conjuntos").getStatus());
        assertEquals(403, ejecutar("POST", "/api/v1/insumos/conjuntos").getStatus());

        autenticar("VIEW_INPUT_SETS");
        assertEquals(200, ejecutar("GET", "/api/v1/insumos/conjuntos").getStatus());
        assertEquals(403, ejecutar("POST", "/api/v1/insumos/conjuntos").getStatus());
        assertEquals(403, ejecutar("PUT", "/api/v1/insumos/conjuntos/7").getStatus());
        assertEquals(403, ejecutar("PATCH", "/api/v1/insumos/conjuntos/7/estado").getStatus());

        autenticar("VIEW_INPUT_SETS", "ACTION_INPUT_SETS_CREATE", "ACTION_INPUT_SETS_EDIT");
        assertEquals(200, ejecutar("PATCH", "/api/v1/insumos/conjuntos/7/estado").getStatus());
        assertEquals(200, ejecutar("POST", "/api/v1/insumos/conjuntos").getStatus());
        assertEquals(200, ejecutar("PUT", "/api/v1/insumos/conjuntos/7").getStatus());
    }

    @Test
    void recibirComprasExigeAccionDeRecepcionSinPermisoDeEdicion() throws Exception {
        for (String path : List.of("/api/v1/compras/7/recibir", "/api/v1/detalles-compra/8/recibir")) {
            String method = path.contains("detalles-compra") ? "PATCH" : "POST";
            autenticar("VIEW_PURCHASES", "ACTION_PURCHASES_EDIT");
            assertEquals(403, ejecutar(method, path).getStatus());

            autenticar("VIEW_PURCHASES", "ACTION_PURCHASES_RECEIVE");
            assertEquals(200, ejecutar(method, path).getStatus());

            autenticar("VIEW_PURCHASES", "ACTION_WAREHOUSE_RECEIPTS_RECEIVE");
            assertEquals(200, ejecutar(method, path).getStatus());

            autenticar("ACTION_PURCHASES_RECEIVE");
            assertEquals(403, ejecutar(method, path).getStatus());
        }
    }

    @Test
    void rhNoHeredaPermisosDeEmpleadosNiUsuarios() throws Exception {
        autenticar("VIEW_EMPLOYEES", "VIEW_USERS");
        assertEquals(403, ejecutar("GET", "/api/v1/rh/resumen").getStatus());

        autenticar("VIEW_HR");
        assertEquals(200, ejecutar("GET", "/api/v1/rh/resumen").getStatus());
        assertEquals(403, ejecutar("GET", "/api/v1/empleados").getStatus());
    }

    private void autenticar(String... authorities) {
        var granted = List.of(authorities).stream().map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("usuario", "n/a", granted));
    }

    private MockHttpServletResponse ejecutar(String method, String path) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRequestURI(path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
