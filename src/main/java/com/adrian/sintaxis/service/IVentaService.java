package com.adrian.sintaxis.service;

import com.adrian.sintaxis.dto.ReporteVentaDTO;
import com.adrian.sintaxis.dto.VentaCreacionResult;
import com.adrian.sintaxis.dto.VentaRequestDTO;
import com.adrian.sintaxis.dto.VentaResponseDTO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public interface IVentaService {

    VentaResponseDTO guardar(VentaRequestDTO dto);
    VentaCreacionResult guardarConIdempotencia(VentaRequestDTO dto, String idempotencyKey);
    Optional<VentaResponseDTO> buscarPorId(Long id);
    List<VentaResponseDTO> listarTodos();
    VentaResponseDTO actualizar(Long id, VentaRequestDTO dto);
    void eliminar(Long id);

    List<VentaResponseDTO> buscarPorCliente(Long idCliente);
    List<VentaResponseDTO> misVentas(String email);
    List<VentaResponseDTO> buscarPorEstado(String estado);
    List<VentaResponseDTO> buscarPorRangoFechas(LocalDateTime desde, LocalDateTime hasta);
    VentaResponseDTO cambiarEstado(Long id, String nuevoEstado);
    VentaResponseDTO aplicarResultadoPago(Long idVenta, Long paymentId, String mpStatus,
                                          String mpStatusDetail, BigDecimal montoConfirmado);

    Double totalRecaudado(LocalDateTime desde, LocalDateTime hasta);
    Map<String, Long> ventasPorEstado();
    List<ReporteVentaDTO> topClientes();
}
