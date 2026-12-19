package com.adrian.sintaxis.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.List;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Venta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long idVenta;
    private LocalDateTime fecha;
    private String estado; // "Pendiente", "Pagada", "Entregada", "Cancelada"
    private String metodoPago; // "Efectivo", "Tarjeta", "Transferencia"
    private Double subtotal;
    private Double descuento;
    private Double total;
    private boolean activo;

    // ===== Idempotencia de checkout =====
    // Clave única por intento de compra (header Idempotency-Key o requestId).
    // La restricción única resuelve carreras concurrentes: dos POST paralelos
    // con la misma clave no pueden crear dos ventas ni decrementar stock dos veces.
    // Nullable porque las ventas históricas/backoffice pueden no traer clave.
    @Column(unique = true)
    private String idempotencyKey;

    // ===== Mercado Pago (Checkout Pro) =====
    private String mpPreferenceId;
    @Column(columnDefinition = "TEXT")
    private String mpInitPoint;
    @Column(columnDefinition = "TEXT")
    private String mpSandboxInitPoint;
    private Long mpPaymentId;
    private String mpStatus;
    private String mpStatusDetail;
    // Las columnas se agregaron con ddl-auto=update sobre una tabla ya poblada.
    // El default a nivel de base de datos permite que PostgreSQL complete las
    // filas históricas sin violar el NOT NULL; la inicialización Java cubre las
    // ventas nuevas y las entidades creadas antes de persistir.
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean puntosOtorgados = false;
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean stockRestaurado = false;

    @ManyToOne
    @JoinColumn(name = "cliente_id_cliente")
    private Cliente cliente;

    @OneToMany(mappedBy = "venta", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<DetalleVenta> detalles;
}
