package com.adrian.sintaxis.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Registro de notificaciones de Mercado Pago ya procesadas. La clave lógica
 * es la combinación (data.id, type), ambos normalizados, y la restricción
 * única de base de datos es la que resuelve carreras concurrentes.
 */
@Entity
@Table(name = "mercadopago_webhook_events",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_mp_webhook_data_id_tipo",
                columnNames = {"data_id", "tipo"}))
@Getter
@Setter
@NoArgsConstructor
public class MercadoPagoWebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "data_id", nullable = false)
    private String dataId;

    @Column(nullable = false)
    private String tipo;

    @Column(nullable = false)
    private LocalDateTime recibidoEn;
}
