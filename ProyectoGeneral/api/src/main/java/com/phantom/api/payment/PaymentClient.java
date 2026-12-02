package com.phantom.api.payment;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.phantom.api.exception.PaymentException;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;

@Component
public class PaymentClient {
    private final RestClient http;
    private final ObjectMapper json;

    public PaymentClient(ObjectMapper json, @Value("${app.payments.url:http://localhost:8092}") String url,
                         @Value("${app.payments.token:}") String token) {
        this.json = json;
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
        var factory = new JdkClientHttpRequestFactory(client);
        factory.setReadTimeout(Duration.ofSeconds(3));
        http = RestClient.builder().baseUrl(url).requestFactory(factory)
                .defaultHeader("Authorization", "Bearer " + token).build();
    }

    public String autorizar(UUID operacion, long importeCentavos, CheckoutRequest.Escenario escenario) {
        var solicitud = new Authorization(operacion, importeCentavos, "PEN", escenario);
        Decision decision;
        try {
            byte[] body = json.writeValueAsBytes(solicitud);
            decision = http.post().uri("/internal/v1/authorizations")
                    .header("X-Request-ID", Objects.toString(MDC.get("requestId"), ""))
                    .contentType(MediaType.APPLICATION_JSON)
                    .contentLength(body.length)
                    .body(body).retrieve().body(Decision.class);
        } catch (JsonProcessingException | RestClientException failure) {
            throw noDisponible();
        }
        if (decision == null || !operacion.equals(decision.operacion())
                || importeCentavos != decision.importeCentavos() || !"PEN".equals(decision.moneda())) {
            throw noDisponible();
        }
        if ("RECHAZADO".equals(decision.estado())) {
            throw new PaymentException(HttpStatus.PAYMENT_REQUIRED, "PAGO_RECHAZADO",
                    "La pasarela rechazó el pago de prueba. Selecciona otro escenario para continuar.");
        }
        if (!"APROBADO".equals(decision.estado()) || decision.referencia() == null
                || !decision.referencia().matches("SIM-[a-f0-9]{32}")) {
            throw noDisponible();
        }
        return decision.referencia();
    }

    private PaymentException noDisponible() {
        return new PaymentException(HttpStatus.SERVICE_UNAVAILABLE, "PASARELA_NO_DISPONIBLE",
                "La pasarela de pruebas no está disponible. Intenta nuevamente con el mismo carrito.");
    }

    private record Authorization(UUID operacion, long importeCentavos, String moneda,
                                 CheckoutRequest.Escenario escenario) {}
    private record Decision(UUID operacion, long importeCentavos, String moneda, String estado, String referencia) {}
}
