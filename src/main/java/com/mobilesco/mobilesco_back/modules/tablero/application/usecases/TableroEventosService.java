package com.mobilesco.mobilesco_back.modules.tablero.application.usecases;

import java.io.IOException;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
public class TableroEventosService {
    private final Set<SseEmitter> conexiones = ConcurrentHashMap.newKeySet();

    public SseEmitter conectar() {
        SseEmitter emisor = new SseEmitter(300_000L);
        conexiones.add(emisor);
        emisor.onCompletion(() -> conexiones.remove(emisor));
        emisor.onTimeout(() -> conexiones.remove(emisor));
        emisor.onError(error -> conexiones.remove(emisor));
        try {
            emisor.send(SseEmitter.event().name("conectado").data(Instant.now().toString()));
        } catch (IOException error) {
            conexiones.remove(emisor);
            emisor.completeWithError(error);
        }
        return emisor;
    }

    public void emitirCambio() {
        enviar("cambio");
    }

    /** Mantiene abierta la conexión: nginx la cierra tras 60 segundos sin datos. */
    @Scheduled(fixedRate = 25_000)
    public void latido() {
        enviar("latido");
    }

    private void enviar(String evento) {
        for (SseEmitter emisor : conexiones) {
            try {
                emisor.send(SseEmitter.event().name(evento).data(Instant.now().toString()));
            } catch (Exception error) {
                conexiones.remove(emisor);
                emisor.complete();
            }
        }
    }
}
