package com.adrian.sintaxis.service;

import com.adrian.sintaxis.exception.ImagenStorageException;
import com.adrian.sintaxis.exception.TipoArchivoInvalidoException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Único punto de almacenamiento y entrega de imágenes.
 *
 * Endurecimiento aplicado:
 * - El formato se detecta por magic bytes, nunca por el Content-Type ni por la
 *   extensión que envía el navegador (evita HTML/SVG/JS disfrazados de imagen).
 * - El nombre y la extensión se generan en el servidor.
 * - La lectura valida el nombre, normaliza y confirma el confinamiento al
 *   directorio de uploads (anti path traversal).
 * - La respuesta fuerza nosniff y un Content-Type de imagen conocido.
 */
@Service
public class ImagenStorageService {

    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final Pattern NOMBRE_SEGURO =
            Pattern.compile("^[A-Za-z0-9][A-Za-z0-9._-]{0,200}$");
    private static final Pattern EXTENSION_PERMITIDA =
            Pattern.compile(".*\\.(jpg|jpeg|png|gif|webp)$", Pattern.CASE_INSENSITIVE);

    @Value("${upload.path:uploads/}")
    private String uploadPath;

    public String guardarImagen(MultipartFile imagen) {
        if (imagen == null || imagen.isEmpty()) {
            return null;
        }

        byte[] bytes;
        try {
            bytes = imagen.getBytes();
        } catch (IOException e) {
            throw new ImagenStorageException("No se pudo leer la imagen: " + e.getMessage(), e);
        }

        if (bytes.length == 0) {
            return null;
        }
        if (bytes.length > MAX_BYTES) {
            throw new TipoArchivoInvalidoException("La imagen supera el límite de 5 MB");
        }

        String extension = detectarExtension(bytes);
        String nombreArchivo = UUID.randomUUID() + "_" + System.currentTimeMillis() + extension;

        try {
            Path root = raizUploads();
            Files.createDirectories(root);
            Path destino = root.resolve(nombreArchivo).normalize();
            if (!destino.startsWith(root)) {
                throw new ImagenStorageException("Ruta de imagen inválida");
            }
            Files.write(destino, bytes, StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            throw new ImagenStorageException("Error al guardar la imagen: " + e.getMessage(), e);
        }

        return "/api/imagenes/" + nombreArchivo;
    }

    public ResponseEntity<Resource> obtenerImagen(String nombreArchivo) {
        if (nombreArchivo == null
                || !NOMBRE_SEGURO.matcher(nombreArchivo).matches()
                || !EXTENSION_PERMITIDA.matcher(nombreArchivo).matches()
                || nombreArchivo.contains("..")) {
            return ResponseEntity.notFound().build();
        }

        Path root = raizUploads();
        Path ruta = root.resolve(nombreArchivo).normalize();
        if (!ruta.startsWith(root) || !Files.isRegularFile(ruta)) {
            return ResponseEntity.notFound().build();
        }

        try {
            byte[] bytes = Files.readAllBytes(ruta);
            String extension = detectarExtension(bytes);
            MediaType mediaType = mediaTypePara(extension);

            Resource recurso = new ByteArrayResource(bytes);
            return ResponseEntity.ok()
                    .contentType(mediaType)
                    .header("X-Content-Type-Options", "nosniff")
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "inline; filename=\"" + nombreArchivo + "\"")
                    .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic())
                    .body(recurso);
        } catch (TipoArchivoInvalidoException e) {
            // Archivo legado que no es una imagen real: no se sirve.
            return ResponseEntity.notFound().build();
        } catch (IOException e) {
            throw new ImagenStorageException("Error al leer la imagen: " + e.getMessage(), e);
        }
    }

    private Path raizUploads() {
        return Paths.get(uploadPath).toAbsolutePath().normalize();
    }

    private String detectarExtension(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return ".jpg";
        }
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 'P'
                && bytes[2] == 'N'
                && bytes[3] == 'G'
                && (bytes[4] & 0xFF) == 0x0D
                && (bytes[5] & 0xFF) == 0x0A
                && (bytes[6] & 0xFF) == 0x1A
                && (bytes[7] & 0xFF) == 0x0A) {
            return ".png";
        }
        if (startsWith(bytes, "GIF87a") || startsWith(bytes, "GIF89a")) {
            return ".gif";
        }
        if (bytes.length >= 12
                && startsWith(bytes, "RIFF")
                && new String(bytes, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) {
            return ".webp";
        }
        throw new TipoArchivoInvalidoException(
                "Formato no permitido. Solo se aceptan imágenes JPG, PNG, GIF o WEBP");
    }

    private boolean startsWith(byte[] bytes, String prefijo) {
        byte[] esperado = prefijo.getBytes(StandardCharsets.US_ASCII);
        if (bytes.length < esperado.length) {
            return false;
        }
        for (int i = 0; i < esperado.length; i++) {
            if (bytes[i] != esperado[i]) {
                return false;
            }
        }
        return true;
    }

    private MediaType mediaTypePara(String extension) {
        return switch (extension.toLowerCase(Locale.ROOT)) {
            case ".png" -> MediaType.IMAGE_PNG;
            case ".gif" -> MediaType.IMAGE_GIF;
            case ".webp" -> MediaType.parseMediaType("image/webp");
            default -> MediaType.IMAGE_JPEG;
        };
    }
}
