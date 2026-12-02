package com.phantom.api.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record CheckoutRequest(
        @NotNull(message = "La clave del intento es obligatoria") UUID clave,
        @NotNull(message = "Selecciona un escenario de pago") Escenario escenario,
        @NotNull @Positive @Max(9_999_999_999L) Long totalMostradoCentavos,
        @NotEmpty(message = "Agrega al menos un producto") @Size(max = 100)
        List<@NotNull @Valid Linea> detalles
) {
    public enum Escenario { APROBADO, RECHAZADO, INDISPONIBLE }

    public record Linea(@NotNull @Positive Long productoId, @NotNull @Min(1) @Max(10000) Integer cantidad) {}
}
