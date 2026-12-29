package com.adrian.sintaxis.repository;

import com.adrian.sintaxis.model.MercadoPagoWebhookEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MercadoPagoWebhookEventRepository extends JpaRepository<MercadoPagoWebhookEvent, Long> {

    boolean existsByDataIdAndTipo(String dataId, String tipo);

    boolean existsByDataIdAndTipoAndMpStatus(String dataId, String tipo, String mpStatus);
}
