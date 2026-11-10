package com.mobilesco.mobilesco_back.modules.tablero.infrastructure.in.api;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.mobilesco.mobilesco_back.modules.tablero.application.usecases.TableroEventosService;

class TableroCambiosInterceptorTest {
    @Test
    void avisaAlTableroSoloTrasUnCambioExitoso() {
        var eventos = mock(TableroEventosService.class);
        var interceptor = new TableroCambiosInterceptor(eventos);
        var compra = new MockHttpServletRequest("POST", "/api/v1/compras");
        var respuesta = new MockHttpServletResponse();
        respuesta.setStatus(201);
        interceptor.afterCompletion(compra, respuesta, new Object(), null);
        var salida = new MockHttpServletRequest("POST", "/api/v1/salidas-insumos");
        interceptor.afterCompletion(salida, respuesta, new Object(), null);
        verify(eventos, times(2)).emitirCambio();

        var salidaFallida = new MockHttpServletRequest("POST", "/api/v1/salidas-insumos");
        var error = new MockHttpServletResponse();
        error.setStatus(400);
        var sinEvento = mock(TableroEventosService.class);
        new TableroCambiosInterceptor(sinEvento).afterCompletion(salidaFallida, error, new Object(), null);
        verify(sinEvento, never()).emitirCambio();
    }
}
