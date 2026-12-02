package com.phantom.api.payment;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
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
        Escenario escenario,
        TarjetaPrueba tarjetaPrueba,
        @NotNull @Positive @Max(9_999_999_999L) Long totalMostradoCentavos,
        @NotEmpty(message = "Agrega al menos un producto") @Size(max = 100)
        List<@NotNull @Valid Linea> detalles
) {
    @AssertTrue(message = "Selecciona una tarjeta de prueba válida")
    @JsonIgnore
    public boolean isInstrumentoValido() {
        return (escenario == null) != (tarjetaPrueba == null);
    }

    public Escenario escenarioValidado() {
        return tarjetaPrueba == null ? escenario : tarjetaPrueba.escenario;
    }

    public String instrumentoIdempotente() {
        return tarjetaPrueba == TarjetaPrueba.MASTERCARD_PRUEBA
                ? tarjetaPrueba.name()
                : escenarioValidado().name();
    }

    public enum TarjetaPrueba {
        VISA_PRUEBA(Escenario.APROBADO),
        MASTERCARD_PRUEBA(Escenario.APROBADO),
        VISA_RECHAZADA(Escenario.RECHAZADO),
        VISA_INDISPONIBLE(Escenario.INDISPONIBLE);

        private final Escenario escenario;

        TarjetaPrueba(Escenario escenario) {
            this.escenario = escenario;
        }
    }

    public enum Escenario { APROBADO, RECHAZADO, INDISPONIBLE }

    public record Linea(@NotNull @Positive Long productoId, @NotNull @Min(1) @Max(10000) Integer cantidad) {}
}
