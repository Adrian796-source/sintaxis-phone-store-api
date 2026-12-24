package com.adrian.sintaxis.security;

import com.adrian.sintaxis.dto.AccesorioPublicDTO;
import com.adrian.sintaxis.dto.AccesorioResponseDTO;
import com.adrian.sintaxis.dto.CelularPublicDTO;
import com.adrian.sintaxis.dto.CelularResponseDTO;
import com.adrian.sintaxis.dto.ProductoPublicDTO;
import com.adrian.sintaxis.dto.ProductoResponseDTO;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

/**
 * Proyecta respuestas del catálogo según el rol: el público/CLIENTE recibe
 * DTOs públicos sin campos internos (stock mínimo, flag activo) y ADMIN o
 * EMPLEADO recibe el DTO completo de backoffice.
 */
public final class ResponseViews {

    private ResponseViews() {
    }

    public static boolean isStaff() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return false;
        }
        return auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority())
                        || "ROLE_EMPLEADO".equals(a.getAuthority()));
    }

    public static Object celular(CelularResponseDTO dto) {
        return isStaff() ? dto : CelularPublicDTO.from(dto);
    }

    public static List<?> celularList(List<CelularResponseDTO> dtos) {
        return isStaff() ? dtos : dtos.stream().map(CelularPublicDTO::from).toList();
    }

    public static Page<?> celularPage(Page<CelularResponseDTO> page) {
        return isStaff() ? page : page.map(CelularPublicDTO::from);
    }

    public static Object accesorio(AccesorioResponseDTO dto) {
        return isStaff() ? dto : AccesorioPublicDTO.from(dto);
    }

    public static List<?> accesorioList(List<AccesorioResponseDTO> dtos) {
        return isStaff() ? dtos : dtos.stream().map(AccesorioPublicDTO::from).toList();
    }

    public static Page<?> accesorioPage(Page<AccesorioResponseDTO> page) {
        return isStaff() ? page : page.map(AccesorioPublicDTO::from);
    }

    public static Object producto(ProductoResponseDTO dto) {
        return isStaff() ? dto : ProductoPublicDTO.from(dto);
    }
}
