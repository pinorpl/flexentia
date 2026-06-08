package com.flexentia.gateway.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * Controlador de fallback para el Circuit Breaker de Resilience4j.
 *
 * Cuando un servicio downstream supera el umbral de fallos el CB abre y redirige
 * las peticiones a {@code forward:/fallback/503}. Este endpoint devuelve un JSON
 * uniforme con estado 503 en lugar de una página de error HTML.
 *
 * Nota: {@code /fallback/**} está en la lista de rutas públicas del JwtAuthFilter,
 * por lo que no requiere JWT aunque la ruta original sí lo requiriese.
 */
@RestController
public class FallbackController {

    @RequestMapping(value = "/fallback/503", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<ResponseEntity<Map<String, Object>>> serviceUnavailable() {
        return Mono.just(
            ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of(
                    "status",  503,
                    "error",   "Service Unavailable",
                    "message", "The service is temporarily unavailable. Please try again later."
                ))
        );
    }
}
