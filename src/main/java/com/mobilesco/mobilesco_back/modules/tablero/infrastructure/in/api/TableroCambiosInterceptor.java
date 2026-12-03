package com.mobilesco.mobilesco_back.modules.tablero.infrastructure.in.api;

import java.util.List;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.mobilesco.mobilesco_back.config.ApiPaths;
import com.mobilesco.mobilesco_back.modules.tablero.application.usecases.TableroEventosService;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class TableroCambiosInterceptor implements WebMvcConfigurer, HandlerInterceptor {
    private static final List<String> RUTAS = List.of(
            ApiPaths.COMPRAS, ApiPaths.DETALLES_COMPRA, ApiPaths.CUENTAS_POR_PAGAR,
            ApiPaths.SALIDAS_INSUMOS, ApiPaths.INSUMOS, ApiPaths.REQUISICIONES_ALMACEN,
            ApiPaths.PRODUCTOS, ApiPaths.COTIZACIONES, ApiPaths.ABASTECIMIENTO,
            ApiPaths.ORDENES_PRODUCCION, ApiPaths.PEDIDOS_VENTA, ApiPaths.CUENTAS_POR_COBRAR);

    private final TableroEventosService eventosService;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns(ApiPaths.API_VERSION + "/**");
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
            Object handler, Exception exception) {
        String metodo = request.getMethod();
        if (exception != null || response.getStatus() < 200 || response.getStatus() >= 300
                || !("POST".equals(metodo) || "PUT".equals(metodo)
                     || "PATCH".equals(metodo) || "DELETE".equals(metodo))) return;

        String ruta = request.getRequestURI();
        if (RUTAS.stream().anyMatch(base -> ruta.equals(base) || ruta.startsWith(base + "/"))) {
            eventosService.emitirCambio();
        }
    }
}
