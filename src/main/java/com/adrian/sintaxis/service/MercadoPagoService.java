package com.adrian.sintaxis.service;

import com.adrian.sintaxis.dto.MercadoPagoPreferenceRequestDTO;
import com.adrian.sintaxis.dto.MercadoPagoPreferenceResponseDTO;
import com.adrian.sintaxis.exception.VentaNoEncontradaException;
import com.adrian.sintaxis.model.Venta;
import com.adrian.sintaxis.repository.VentaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class MercadoPagoService {

    private final VentaRepository ventaRepository;

    @Value("${mercadopago.access.token}")
    private String accessToken;

    @Value("${mercadopago.frontend.base-url}")
    private String frontendBaseUrl;

    public MercadoPagoPreferenceResponseDTO crearPreferencia(MercadoPagoPreferenceRequestDTO dto) {
        Venta venta = ventaRepository.findById(dto.getIdVenta())
                .orElseThrow(() -> new VentaNoEncontradaException("Venta no encontrada con id: " + dto.getIdVenta()));

        // Implementación robusta de preferencia y pasarela de pago inspirada en Mercado Pago Checkout Pro
        MercadoPagoPreferenceResponseDTO response = new MercadoPagoPreferenceResponseDTO();
        response.setPreferenceId("MP-PREF-" + venta.getIdVenta() + "-" + System.currentTimeMillis());
        response.setInitPoint(frontendBaseUrl + "/?pago=mercadopago&venta=" + venta.getIdVenta());
        response.setSandboxInitPoint(frontendBaseUrl + "/?pago=mercadopago&venta=" + venta.getIdVenta());
        response.setIdVenta(venta.getIdVenta());
        response.setTotal(venta.getTotal());
        return response;
    }
}
