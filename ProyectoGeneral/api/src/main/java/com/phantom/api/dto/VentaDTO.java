package com.phantom.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VentaDTO {
    private Long id;
    private OffsetDateTime fecha;
    private BigDecimal total;
    private Integer cantidadItems;
    private String numeroOrden;
    private String referenciaPago;
    private UsuarioResumenDTO usuario;
    private List<DetalleVentaDTO> detalles;
}