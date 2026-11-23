package com.mobilesco.mobilesco_back.modules.compra.infrastructure.in.api.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.lang.reflect.Method;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;


class DetalleCompraControllerTest {

    private static final String PERMISO_VER_COMPRAS = "hasAuthority('VIEW_PURCHASES')";

    @Test
    void soloLaRecepcionModificaDetallesDesdeLaApi() throws Exception {
        assertPreAuthorize("recibirParcial", "hasAuthority('VIEW_PURCHASES') and hasAnyAuthority('ACTION_PURCHASES_RECEIVE','ACTION_WAREHOUSE_RECEIPTS_RECEIVE')",
                Long.class, Double.class, String.class, String.class, String.class, String.class);
        assertEquals(0, java.util.Arrays.stream(DetalleCompraController.class.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(org.springframework.web.bind.annotation.PostMapping.class)
                        || method.isAnnotationPresent(org.springframework.web.bind.annotation.PutMapping.class)
                        || method.isAnnotationPresent(org.springframework.web.bind.annotation.DeleteMapping.class))
                .count());
    }

    @Test
    void endpointsDeLecturaDeDetalleCompraRequierenPermiso() throws Exception {
        assertPreAuthorize("obtenerPorId", PERMISO_VER_COMPRAS, Long.class);
        assertPreAuthorize("listarPorCompra", PERMISO_VER_COMPRAS, Long.class);
        assertPreAuthorize("listarPorInsumo", PERMISO_VER_COMPRAS, Long.class);
    }

    private void assertPreAuthorize(String methodName, String expectedValue, Class<?>... parameterTypes) throws Exception {
        Method method = DetalleCompraController.class.getMethod(methodName, parameterTypes);
        PreAuthorize preAuthorize = method.getAnnotation(PreAuthorize.class);

        assertNotNull(preAuthorize);
        assertEquals(expectedValue, preAuthorize.value());
    }
}
