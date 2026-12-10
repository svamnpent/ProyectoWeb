package com.phantom.api.controller;

import com.phantom.api.dto.VentaDTO;
import com.phantom.api.dto.request.VentaRequestDTO;
import com.phantom.api.service.VentaService;
import com.phantom.api.exception.PaymentException;
import org.springframework.beans.factory.annotation.Value;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Compras del usuario autenticado. */
@RestController
@RequestMapping("/api/v1/ventas")
@RequiredArgsConstructor
public class VentaController {

    private final VentaService ventaService;

    @Value("${app.sales.legacy-direct-enabled:false}")
    private boolean ventaDirecta;

    @Value("${app.payments.enabled:false}")
    private boolean checkoutHabilitado;

    // Historial de compras del usuario autenticado
    @GetMapping("/mias")
    public ResponseEntity<List<VentaDTO>> obtenerMisVentas() {
        return ResponseEntity.ok(ventaService.obtenerMisVentas());
    }

    // Dueño de la venta o personal de la tienda (se valida en el servicio)
    @GetMapping("/{id}")
    public ResponseEntity<VentaDTO> obtenerPorId(@PathVariable Long id) {
        return ResponseEntity.ok(ventaService.obtenerPorId(id));
    }

    @PostMapping
    public ResponseEntity<VentaDTO> crear(@Valid @RequestBody VentaRequestDTO request) {
        if (!ventaDirecta || checkoutHabilitado) {
            throw new PaymentException(HttpStatus.CONFLICT, "REQUERIR_CHECKOUT",
                    "Confirma la compra desde el carrito con la pasarela de pagos.");
        }
        return new ResponseEntity<>(ventaService.crear(request), HttpStatus.CREATED);
    }
}
