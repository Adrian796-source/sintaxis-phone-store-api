package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.dto.CelularRequestDTO;
import com.adrian.sintaxis.dto.CelularResponseDTO;
import com.adrian.sintaxis.security.ResponseViews;
import com.adrian.sintaxis.service.ICelularService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/celulares")
@RequiredArgsConstructor
@Tag(name = "Celulares", description = "Gestión de celulares. Los GET son públicos, POST/PUT/DELETE requieren rol ADMIN o EMPLEADO.")
public class CelularController {

    private final ICelularService celularService;

    // Acepta imagen
    @Operation(summary = "Crear celular con imagen", description = "Registra un nuevo celular en el sistema. Requiere rol ADMIN o EMPLEADO.")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> guardarConImagen(
            @RequestPart("celular") @Valid CelularRequestDTO dto,
            @RequestPart(value = "imagen", required = false) MultipartFile imagen) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ResponseViews.celular(celularService.guardar(dto, imagen)));
    }

    // POST sin imagen (para compatibilidad)
    @Operation(summary = "Crear celular sin imagen", description = "Registra un nuevo celular en el sistema. Requiere rol ADMIN o EMPLEADO.")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> guardar(@Valid @RequestBody CelularRequestDTO dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ResponseViews.celular(celularService.guardar(dto, null)));
    }


    @Operation(summary = "Buscar celular por ID", description = "Devuelve los datos completos de un celular por su ID.")
    @GetMapping("/{id}")
    public ResponseEntity<?> buscarPorId(@PathVariable Long id) {
        return celularService.buscarPorId(id)
                .<ResponseEntity<?>>map(dto -> ResponseEntity.ok(ResponseViews.celular(dto)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @Operation(summary = "Listar todos los celulares", description = "Devuelve todos los celulares paginados, ordenados por subcategoría (marca) ASC y luego por ID DESC, con los que no tienen subcategoría al final. Usar page y size para navegar.")
    @GetMapping
    public ResponseEntity<?> listarTodos(
            @PageableDefault(size = 10, sort = "nombre") Pageable pageable) {
        return ResponseEntity.ok(ResponseViews.celularPage(celularService.listarTodos(pageable)));
    }

    @Operation(summary = "Actualizar celular", description = "Modifica los datos de un celular existente. Requiere rol ADMIN o EMPLEADO.")
    @PutMapping("/{id}")
    public ResponseEntity<?> actualizar(@PathVariable Long id, @Valid @RequestBody CelularRequestDTO dto) {
        return ResponseEntity.ok(ResponseViews.celular(celularService.actualizar(id, dto)));
    }

    @Operation(summary = "Eliminar celular", description = "Borrado lógico: marca el celular como inactivo sin eliminarlo de la base de datos. Requiere rol ADMIN o EMPLEADO.")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        celularService.eliminar(id);
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Buscar celulares con filtros", description = "Filtra celulares por marca, sistema operativo, subcategoría, rango de precio y si es libre. Todos los parámetros son opcionales y combinables.")
    @GetMapping("/buscar")
    public ResponseEntity<?> buscarConFiltros(
            @RequestParam(required = false) String marca,
            @RequestParam(required = false) String sistemaOperativo,
            @RequestParam(required = false) Long subcategoriaId,
            @RequestParam(required = false) Double precioMin,
            @RequestParam(required = false) Double precioMax,
            @RequestParam(required = false) Boolean esLibre,
            @PageableDefault(size = 10, sort = "nombre") Pageable pageable) {
        Page<CelularResponseDTO> resultado = celularService.buscarConFiltros(
                marca, sistemaOperativo, subcategoriaId, precioMin, precioMax, esLibre, pageable);
        return ResponseEntity.ok(ResponseViews.celularPage(resultado));
    }

    @Operation(summary = "Reponer stock", description = "Suma la cantidad indicada al stock actual del celular. Requiere rol ADMIN o EMPLEADO.")
    @PreAuthorize("hasAnyRole('ADMIN', 'EMPLEADO')")
    @PatchMapping("/{id}/stock")
    public ResponseEntity<?> reponerStock(@PathVariable Long id, @RequestParam int cantidad) {
        return ResponseEntity.ok(ResponseViews.celular(celularService.reponerStock(id, cantidad)));
    }

    @Operation(summary = "Celulares con stock bajo", description = "Devuelve los celulares cuyo stock actual es menor o igual al stock mínimo configurado. Requiere rol ADMIN o EMPLEADO.")
    @PreAuthorize("hasAnyRole('ADMIN', 'EMPLEADO')")
    @GetMapping("/stock-bajo")
    public ResponseEntity<?> stockBajo() {
        List<CelularResponseDTO> resultado = celularService.stockBajo();
        return ResponseEntity.ok(ResponseViews.celularList(resultado));
    }

    @Operation(summary = "Buscar por modelo", description = "Busca celulares cuyo modelo contenga el texto ingresado. No distingue mayúsculas.")
    @GetMapping("/modelo")
    public ResponseEntity<?> buscarPorModelo(@RequestParam String modelo) {
        List<CelularResponseDTO> resultado = celularService.buscarPorModelo(modelo);
        return ResponseEntity.ok(ResponseViews.celularList(resultado));
    }

    @Operation(summary = "Buscar por sistema operativo", description = "Devuelve todos los celulares con el sistema operativo indicado. Ej: Android, iOS.")
    @GetMapping("/sistema-operativo")
    public ResponseEntity<?> buscarPorSistemaOperativo(@RequestParam String sistemaOperativo) {
        List<CelularResponseDTO> resultado = celularService.buscarPorSistemaOperativo(sistemaOperativo);
        return ResponseEntity.ok(ResponseViews.celularList(resultado));
    }

    @Operation(summary = "Listar celulares libres", description = "Devuelve todos los celulares que no están atados a ningún operador.")
    @GetMapping("/libres")
    public ResponseEntity<?> buscarLibres() {
        List<CelularResponseDTO> resultado = celularService.buscarLibres();
        return ResponseEntity.ok(ResponseViews.celularList(resultado));
    }

    @Operation(summary = "Buscar por rango de almacenamiento", description = "Filtra celulares por capacidad de almacenamiento en GB. Ej: min=64&max=256.")
    @GetMapping("/almacenamiento")
    public ResponseEntity<?> buscarPorRangoAlmacenamiento(@RequestParam int min, @RequestParam int max) {
        List<CelularResponseDTO> resultado = celularService.buscarPorRangoAlmacenamiento(min, max);
        return ResponseEntity.ok(ResponseViews.celularList(resultado));
    }
}
