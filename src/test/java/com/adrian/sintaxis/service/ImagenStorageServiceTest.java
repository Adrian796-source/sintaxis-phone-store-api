package com.adrian.sintaxis.service;

import com.adrian.sintaxis.exception.TipoArchivoInvalidoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ActiveProfiles("test")
class ImagenStorageServiceTest {

    @TempDir
    Path tempDir;

    private ImagenStorageService service;

    @BeforeEach
    void setUp() {
        service = new ImagenStorageService();
        ReflectionTestUtils.setField(service, "uploadPath", tempDir.toString());
    }

    @Test
    void guardarImagen_shouldAcceptRealPngAndIgnoreClientFilename() throws Exception {
        MockMultipartFile archivo = new MockMultipartFile(
                "imagen", "mi-foto.png", "image/png", pngBytes());

        String url = service.guardarImagen(archivo);

        assertThat(url).startsWith("/api/imagenes/").endsWith(".png");
        String nombre = url.substring("/api/imagenes/".length());
        assertThat(Files.exists(tempDir.resolve(nombre))).isTrue();
    }

    @Test
    void guardarImagen_shouldRejectHtmlDisguisedAsImage() {
        MockMultipartFile archivo = new MockMultipartFile(
                "imagen", "foto.png", "image/png",
                "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.guardarImagen(archivo))
                .isInstanceOf(TipoArchivoInvalidoException.class);
    }

    @Test
    void guardarImagen_shouldRejectSvg() {
        MockMultipartFile archivo = new MockMultipartFile(
                "imagen", "logo.svg", "image/svg+xml",
                "<svg xmlns=\"http://www.w3.org/2000/svg\"><script>alert(1)</script></svg>"
                        .getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.guardarImagen(archivo))
                .isInstanceOf(TipoArchivoInvalidoException.class);
    }

    @Test
    void obtenerImagen_shouldRejectPathTraversal() {
        ResponseEntity<?> respuesta = service.obtenerImagen("../secret.txt");
        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

        respuesta = service.obtenerImagen("..%2Fsecret.png");
        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void obtenerImagen_shouldServeWithNosniffAndImageContentType() {
        String url = service.guardarImagen(new MockMultipartFile(
                "imagen", "foto.png", "image/png", pngBytes()));
        String nombre = url.substring("/api/imagenes/".length());

        ResponseEntity<?> respuesta = service.obtenerImagen(nombre);

        assertThat(respuesta.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(respuesta.getHeaders().getFirst("X-Content-Type-Options"))
                .isEqualTo("nosniff");
        assertThat(respuesta.getHeaders().getContentType()).isNotNull();
        assertThat(respuesta.getHeaders().getContentType().toString()).isEqualTo("image/png");
    }

    private byte[] pngBytes() {
        byte[] firma = new byte[]{
                (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A
        };
        byte[] contenido = "contenido-de-prueba".getBytes(StandardCharsets.UTF_8);
        byte[] resultado = new byte[firma.length + contenido.length];
        System.arraycopy(firma, 0, resultado, 0, firma.length);
        System.arraycopy(contenido, 0, resultado, firma.length, contenido.length);
        return resultado;
    }
}
