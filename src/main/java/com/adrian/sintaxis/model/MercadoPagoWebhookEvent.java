package com.adrian.sintaxis.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Registro de notificaciones de Mercado Pago ya procesadas. La clave lógica
 * es la combinación (data.id, type, mp_status), todos normalizados, y la
 * restricción única de base de datos es la que resuelve carreras concurrentes.
 * Incluir mp_status permite procesar pending -> approved del mismo pago sin
 * duplicar efectos de un reintento idéntico.
 */
@Entity
@Table(name = "mercadopago_webhook_events",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_mp_webhook_data_id_tipo_status",
                columnNames = {"data_id", "tipo", "mp_status"}))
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

    @Column(name = "mp_status")
    private String mpStatus;

    @Column(nullable = false)
    private LocalDateTime recibidoEn;
}
