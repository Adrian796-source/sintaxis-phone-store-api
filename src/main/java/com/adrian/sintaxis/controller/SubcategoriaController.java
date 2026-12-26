package com.adrian.sintaxis.controller;

import com.adrian.sintaxis.dto.SubcategoriaDTO;
import com.adrian.sintaxis.service.SubcategoriaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/subcategorias")
@Tag(name = "Subcategorías", description = "Gestión de subcategorías para celulares y accesorios")
public class SubcategoriaController {

    private final SubcategoriaService subcategoriaService;

    public SubcategoriaController(SubcategoriaService subcategoriaService) {
        this.subcategoriaService = subcategoriaService;
    }

    @GetMapping
    @Operation(summary = "Listar subcategorías (Público)",
            description = "Sin parámetros devuelve todas. Con `tipo=CELULAR` o `tipo=ACCESORIO` filtra por tipo de producto.")
    public ResponseEntity<List<SubcategoriaDTO>> listar(
            @RequestParam(required = false) String tipo) {
        return ResponseEntity.ok(subcategoriaService.listarPorTipo(tipo));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'EMPLEADO')")
    @Operation(summary = "Crear nueva subcategoría (ADMIN o EMPLEADO)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<SubcategoriaDTO> crear(@Valid @RequestBody SubcategoriaDTO dto) {
        SubcategoriaDTO creada = subcategoriaService.guardar(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(creada);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EMPLEADO')")
    @Operation(summary = "Actualizar subcategoría existente (ADMIN o EMPLEADO)", security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<SubcategoriaDTO> actualizar(@PathVariable Long id, @Valid @RequestBody SubcategoriaDTO dto) {
        SubcategoriaDTO actualizada = subcategoriaService.actualizar(id, dto);
        return ResponseEntity.ok(actualizada);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'EMPLEADO')")
    @Operation(summary = "Eliminar subcategoría (ADMIN o EMPLEADO)",
            description = "Elimina la subcategoría solo si no tiene productos asociados. Si tiene celulares o accesorios vinculados responde 409 Conflict; el admin debe reasignar o eliminar esos productos primero.",
            security = @SecurityRequirement(name = "bearerAuth"))
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        subcategoriaService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}
