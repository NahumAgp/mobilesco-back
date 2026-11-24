package com.mobilesco.mobilesco_back.modules.cotizacion.application.usecases;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.mobilesco.mobilesco_back.modules.cotizacion.infrastructure.in.api.dtos.CotizacionResponseDTO;
import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

class CotizacionWhatsAppServiceTest {
    @Test
    void subePdfYEnviaPlantillaAlNumeroDelCliente() {
        var cotizaciones = mock(CotizacionService.class);
        when(cotizaciones.obtener(7L)).thenReturn(CotizacionResponseDTO.builder()
                .id(7L).folio("COT-2026-00007").clienteWhatsapp("4491234567").build());
        var builder = RestClient.builder().baseUrl("https://graph.facebook.com");
        var servidor = MockRestServiceServer.bindTo(builder).build();
        var servicio = new CotizacionWhatsAppService(cotizaciones, builder.build(),
                "token-test", "123456", "cotizacion_documento", "es_MX", "v27.0");
        servidor.expect(requestTo("https://graph.facebook.com/v27.0/123456/media"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer token-test"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.MULTIPART_FORM_DATA))
                .andRespond(withSuccess("{\"id\":\"media-123\"}", MediaType.APPLICATION_JSON));
        servidor.expect(requestTo("https://graph.facebook.com/v27.0/123456/messages"))
                .andExpect(method(org.springframework.http.HttpMethod.POST))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"to\":\"524491234567\"")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("\"id\":\"media-123\"")))
                .andRespond(withSuccess("{\"messages\":[{\"id\":\"wamid-456\"}]}", MediaType.APPLICATION_JSON));

        String id = servicio.enviar(7L, new MockMultipartFile("archivo", "COT-2026-00007.pdf",
                "application/pdf", "%PDF-1.4\ncontenido".getBytes(java.nio.charset.StandardCharsets.UTF_8)));

        assertEquals("wamid-456", id);
        servidor.verify();
    }

    @Test
    void noEnvíaSinConfiguracion() {
        var cotizaciones = mock(CotizacionService.class);
        var servicio = new CotizacionWhatsAppService(cotizaciones, RestClient.create(),
                "", "", "", "es_MX", "v27.0");

        assertThrows(ValidationException.class, () -> servicio.enviar(7L, null));
        verifyNoInteractions(cotizaciones);
    }

    @Test
    void noEnviaSinNumeroDelCliente() {
        var cotizaciones = mock(CotizacionService.class);
        when(cotizaciones.obtener(7L)).thenReturn(CotizacionResponseDTO.builder()
                .id(7L).folio("COT-2026-00007").build());
        var servicio = new CotizacionWhatsAppService(cotizaciones, RestClient.create(),
                "token-test", "123456", "cotizacion_documento", "es_MX", "v27.0");

        assertThrows(ValidationException.class, () -> servicio.enviar(7L, null));
    }
}
