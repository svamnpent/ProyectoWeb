package com.phantom.api.integration;

import com.phantom.api.exception.PaymentException;
import com.phantom.api.payment.CheckoutRequest.Escenario;
import com.phantom.api.payment.PaymentClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.TestPropertySource;

import java.util.Map;
import java.util.UUID;

import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "app.payments.enabled=true")
class CheckoutFlowIT extends AbstractIntegrationIT {
    private static final String CHECKOUT = "/api/v1/pagos/checkout";

    @MockBean PaymentClient pasarela;

    @Test
    void confirmaElMismoPedidoUnaSolaVez() throws Exception {
        var cliente = registrarUsuario();
        var admin = tokenAdmin();
        long producto = crearProducto(admin, crearCategoria(admin), 2, "19.90");
        when(pasarela.autorizar(any(), eq(1990L), eq(Escenario.APROBADO)))
                .thenReturn("SIM-" + UUID.randomUUID().toString().replace("-", ""));
        UUID clave = UUID.randomUUID();
        var pedido = pedido(producto, clave, "APROBADO", 1990);

        long venta = json(post(CHECKOUT, cliente.token(), pedido)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.referenciaPago", matchesPattern("SIM-[a-f0-9]{32}"))))
                .get("id").asLong();
        post(CHECKOUT, cliente.token(), pedido)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) venta));
        post(CHECKOUT, cliente.token(), pedido(producto, clave, "APROBADO", 2000))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("INTENTO_EN_CONFLICTO"));
        post("/api/v1/ventas", cliente.token(), venta(producto, 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("REQUERIR_CHECKOUT"));

        assertEquals(1, stockEnBD(producto));
        verify(pasarela).autorizar(any(), eq(1990L), eq(Escenario.APROBADO));
    }

    @Test
    void rechazoYCambioDePrecioReviertenElStock() throws Exception {
        var cliente = registrarUsuario();
        var admin = tokenAdmin();
        long producto = crearProducto(admin, crearCategoria(admin), 3, "19.90");
        when(pasarela.autorizar(any(), eq(1990L), eq(Escenario.RECHAZADO)))
                .thenThrow(new PaymentException(HttpStatus.PAYMENT_REQUIRED, "PAGO_RECHAZADO", "Pago rechazado"));

        post(CHECKOUT, cliente.token(), pedido(producto, UUID.randomUUID(), "RECHAZADO", 1990))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.codigo").value("PAGO_RECHAZADO"))
                .andExpect(jsonPath("$.requestId", matchesPattern("[a-f0-9]{32}")));
        post(CHECKOUT, cliente.token(), pedido(producto, UUID.randomUUID(), "APROBADO", 100))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("TOTAL_ACTUALIZADO"));

        assertEquals(3, stockEnBD(producto));
        assertEquals(0, jdbc.queryForObject("select count(*) from ventas where usuario_id = ?",
                Integer.class, cliente.id()));
    }

    private Map<String, Object> pedido(long producto, UUID clave, String escenario, long total) {
        return Map.of("clave", clave, "escenario", escenario, "totalMostradoCentavos", total,
                "detalles", venta(producto, 1).get("detalles"));
    }
}
