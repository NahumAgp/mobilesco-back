package com.mobilesco.mobilesco_back.modules.cotizacion.application.usecases;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.multipart.MultipartFile;

import com.mobilesco.mobilesco_back.modules.shared.application.exceptions.ValidationException;

@Service
public class CotizacionWhatsAppService {
    private final CotizacionService cotizaciones;
    private final RestClient graph;
    private final String token;
    private final String phoneNumberId;
    private final String templateName;
    private final String language;
    private final String version;

    @Autowired
    public CotizacionWhatsAppService(CotizacionService cotizaciones,
            @Value("${WHATSAPP_ACCESS_TOKEN:}") String token,
            @Value("${WHATSAPP_PHONE_NUMBER_ID:}") String phoneNumberId,
            @Value("${WHATSAPP_QUOTE_TEMPLATE:}") String templateName,
            @Value("${WHATSAPP_TEMPLATE_LANGUAGE:es_MX}") String language,
            @Value("${WHATSAPP_GRAPH_VERSION:v27.0}") String version) {
        this(cotizaciones, crearClienteGraph(), token, phoneNumberId, templateName, language, version);
    }

    CotizacionWhatsAppService(CotizacionService cotizaciones, RestClient graph,
            String token, String phoneNumberId, String templateName, String language, String version) {
        this.cotizaciones = cotizaciones;
        this.graph = graph;
        this.token = token;
        this.phoneNumberId = phoneNumberId;
        this.templateName = templateName;
        this.language = language;
        this.version = version;
    }

    private static RestClient crearClienteGraph() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(10_000);
        factory.setReadTimeout(30_000);
        return RestClient.builder().baseUrl("https://graph.facebook.com").requestFactory(factory).build();
    }

    public String enviar(Long cotizacionId, MultipartFile archivo) {
        if (token.isBlank() || phoneNumberId.isBlank() || templateName.isBlank())
            throw new ValidationException("Configura WhatsApp Business: token, número emisor y plantilla aprobada");
        var cotizacion = cotizaciones.obtener(cotizacionId);
        String telefono = normalizarTelefono(cotizacion.getClienteWhatsapp());
        if (telefono == null) throw new ValidationException("El cliente no tiene un número de WhatsApp válido");
        if (archivo == null || archivo.isEmpty() || archivo.getSize() > 16_000_000)
            throw new ValidationException("Adjunta el PDF de la cotización (máximo 16 MB)");
        try {
            byte[] bytes = archivo.getBytes();
            if (bytes.length < 5 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D'
                    || bytes[3] != 'F' || bytes[4] != '-')
                throw new ValidationException("El documento adjunto debe ser un PDF válido");

            String nombre = cotizacion.getFolio() + ".pdf";
            var partes = new LinkedMultiValueMap<String, Object>();
            partes.add("messaging_product", "whatsapp");
            partes.add("type", "application/pdf");
            var archivoPdf = new ByteArrayResource(bytes) {
                @Override public String getFilename() { return nombre; }
            };
            var headersPdf = new HttpHeaders();
            headersPdf.setContentType(MediaType.APPLICATION_PDF);
            partes.add("file", new HttpEntity<>(archivoPdf, headersPdf));
            Map<?, ?> media = graph.post().uri("/{version}/{phoneId}/media", version, phoneNumberId)
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.MULTIPART_FORM_DATA).body(partes).retrieve().body(Map.class);
            String mediaId = media == null || media.get("id") == null ? null : String.valueOf(media.get("id"));
            if (mediaId == null || mediaId.isBlank()) throw new ValidationException("WhatsApp no devolvió el ID del documento");

            var documento = Map.of("id", mediaId, "filename", nombre);
            var parametro = Map.of("type", "document", "document", documento);
            var componente = Map.of("type", "header", "parameters", List.of(parametro));
            var plantilla = Map.of("name", templateName, "language", Map.of("code", language),
                    "components", List.of(componente));
            var mensaje = Map.of("messaging_product", "whatsapp", "to", telefono,
                    "type", "template", "template", plantilla);
            Map<?, ?> respuesta = graph.post().uri("/{version}/{phoneId}/messages", version, phoneNumberId)
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).body(mensaje).retrieve().body(Map.class);
            String messageId = null;
            if (respuesta != null && respuesta.get("messages") instanceof List<?> mensajes
                    && !mensajes.isEmpty() && mensajes.get(0) instanceof Map<?, ?> primero
                    && primero.get("id") != null) messageId = String.valueOf(primero.get("id"));
            if (messageId == null || messageId.isBlank()) throw new ValidationException("WhatsApp no confirmó el envío");
            return messageId;
        } catch (ValidationException ex) {
            throw ex;
        } catch (RestClientException ex) {
            throw new ValidationException("WhatsApp rechazó el envío. Revisa el número, la plantilla y la configuración");
        } catch (java.io.IOException ex) {
            throw new ValidationException("No se pudo leer el PDF de la cotización");
        }
    }

    private String normalizarTelefono(String valor) {
        if (valor == null) return null;
        String digitos = valor.replaceAll("\\D", "");
        if (digitos.length() == 10) digitos = "52" + digitos;
        return digitos.length() >= 11 && digitos.length() <= 15 ? digitos : null;
    }
}
