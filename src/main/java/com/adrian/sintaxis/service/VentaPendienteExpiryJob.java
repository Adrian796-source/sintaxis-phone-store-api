package com.adrian.sintaxis.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Libera el stock reservado por checkouts abandonados. Una venta Pendiente
 * retiene inventario desde su creación; si el pago nunca se completa, debe
 * cancelarse para que otros clientes puedan comprar.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VentaPendienteExpiryJob {

    private final VentaService ventaService;

    @Value("${ventas.pendientes.expiracion-minutos:1440}")
    private int minutosExpiracion;

    @Scheduled(
            fixedDelayString = "${ventas.pendientes.chequeo-ms:300000}",
            initialDelayString = "${ventas.pendientes.chequeo-inicial-ms:60000}")
    public void cancelarPendientesExpiradas() {
        try {
            int canceladas = ventaService.cancelarPendientesExpiradas(minutosExpiracion);
            if (canceladas > 0) {
                log.info("Job de expiración: {} ventas Pendientes canceladas", canceladas);
            }
        } catch (RuntimeException ex) {
            log.error("El job de expiración de ventas falló: {}", ex.getMessage(), ex);
        }
    }
}
