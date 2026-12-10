package com.phantom.api.payment;

import com.phantom.api.dto.VentaDTO;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/pagos")
@ConditionalOnProperty(name = "app.payments.enabled", havingValue = "true")
@RequiredArgsConstructor
public class CheckoutController {
    private final CheckoutService checkout;

    @PostMapping("/checkout")
    public ResponseEntity<VentaDTO> comprar(@Valid @RequestBody CheckoutRequest pedido) {
        var resultado = checkout.comprar(pedido);
        return ResponseEntity.status(resultado.reintento() ? HttpStatus.OK : HttpStatus.CREATED)
                .body(resultado.venta());
    }
}
