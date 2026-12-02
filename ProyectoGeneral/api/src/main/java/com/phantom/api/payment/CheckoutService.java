package com.phantom.api.payment;

import com.phantom.api.config.CacheNames;
import com.phantom.api.dto.VentaDTO;
import com.phantom.api.dto.request.DetalleVentaRequestDTO;
import com.phantom.api.dto.request.VentaRequestDTO;
import com.phantom.api.exception.PaymentException;
import com.phantom.api.security.CurrentUser;
import com.phantom.api.service.VentaService;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.TreeMap;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class CheckoutService {
    private final CurrentUser currentUser;
    private final JdbcTemplate jdbc;
    private final VentaService ventas;
    private final PaymentClient pasarela;

    @Transactional
    @CacheEvict(cacheNames = CacheNames.PRODUCTOS, allEntries = true, condition = "#result != null && !#result.reintento()")
    public Resultado comprar(CheckoutRequest pedido) {
        long cliente = currentUser.getId();
        var cantidades = new TreeMap<Long, Integer>();
        pedido.detalles().forEach(linea -> cantidades.merge(linea.productoId(), linea.cantidad(), Integer::sum));
        String huella = pedido.instrumentoIdempotente() + ":" + pedido.totalMostradoCentavos() + ":" + cantidades;
        int insertados = jdbc.update("""
                INSERT INTO checkout_intentos (usuario_id, clave, huella)
                VALUES (?, ?, ?) ON CONFLICT (usuario_id, clave) DO NOTHING
                """, cliente, pedido.clave(), huella);
        if (insertados == 0) {
            var anterior = jdbc.queryForObject("""
                    SELECT huella, venta_id FROM checkout_intentos WHERE usuario_id = ? AND clave = ? FOR UPDATE
                    """, (rs, i) -> new Intento(rs.getString("huella"), rs.getObject("venta_id", Long.class)),
                    cliente, pedido.clave());
            if (!huella.equals(anterior.huella())) {
                throw new PaymentException(HttpStatus.CONFLICT, "INTENTO_EN_CONFLICTO",
                        "Esta clave ya corresponde a otra compra. Genera un nuevo intento.");
            }
            if (anterior.ventaId() == null) {
                throw new PaymentException(HttpStatus.CONFLICT, "COMPRA_ANULADA",
                        "Este intento corresponde a una compra anulada.");
            }
            return new Resultado(ventas.obtenerPorId(anterior.ventaId()), true);
        }

        var detalles = cantidades.entrySet().stream()
                .map(linea -> new DetalleVentaRequestDTO(linea.getKey(), linea.getValue())).toList();
        var solicitud = new VentaRequestDTO(cliente, detalles);
        UUID operacion = UUID.nameUUIDFromBytes((cliente + ":" + pedido.clave()).getBytes(StandardCharsets.UTF_8));
        VentaDTO venta = ventas.crearConPago(solicitud, total -> {
            long centavos = total.movePointRight(2).longValueExact();
            if (centavos <= 0 || centavos > 9_999_999_999L) {
                throw new PaymentException(HttpStatus.BAD_REQUEST, "IMPORTE_INVALIDO",
                        "El total de esta compra está fuera del rango permitido.");
            }
            if (centavos != pedido.totalMostradoCentavos()) {
                throw new PaymentException(HttpStatus.CONFLICT, "TOTAL_ACTUALIZADO",
                        "El precio del carrito cambió. Revisa el nuevo total antes de confirmar.");
            }
            return pasarela.autorizar(operacion, centavos, pedido.escenarioValidado());
        });
        jdbc.update("UPDATE checkout_intentos SET venta_id = ? WHERE usuario_id = ? AND clave = ?",
                venta.getId(), cliente, pedido.clave());
        jdbc.update("""
                INSERT INTO notificaciones_compra (venta_id, numero_orden, destinatario, total, referencia_pago, request_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """, venta.getId(), venta.getNumeroOrden(), venta.getUsuario().getEmail(),
                venta.getTotal(), venta.getReferenciaPago(), MDC.get("requestId"));
        return new Resultado(venta, false);
    }

    private record Intento(String huella, Long ventaId) {}
    public record Resultado(VentaDTO venta, boolean reintento) {}
}
