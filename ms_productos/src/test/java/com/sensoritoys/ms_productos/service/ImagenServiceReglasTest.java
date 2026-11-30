package com.sensoritoys.ms_productos.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import jakarta.persistence.EntityNotFoundException;

class ImagenServiceReglasTest {

    @TempDir
    Path directorio;

    private MockMultipartFile imagen(String tipo, byte[] contenido) {
        return new MockMultipartFile("archivo", "original", tipo, contenido);
    }

    @Test
    void elArchivoGuardadoTieneElMismoContenidoQueElSubido() throws IOException {
        ImagenService servicio = new ImagenService(directorio.toString());
        byte[] contenido = {10, 20, 30, 40};

        String nombre = servicio.guardar(imagen("image/png", contenido));

        assertArrayEquals(contenido, Files.readAllBytes(directorio.resolve(nombre)));
    }

    @Test
    void laExtensionDependeDelTipoDeContenidoYNoDelNombreOriginal() {
        ImagenService servicio = new ImagenService(directorio.toString());

        assertTrue(servicio.guardar(imagen("image/jpeg", new byte[] {1})).endsWith(".jpg"));
        assertTrue(servicio.guardar(imagen("image/png", new byte[] {1})).endsWith(".png"));
        assertTrue(servicio.guardar(imagen("image/webp", new byte[] {1})).endsWith(".webp"));
    }

    @Test
    void cadaSubidaRecibeUnNombreDistintoParaNoPisarOtrasImagenes() {
        ImagenService servicio = new ImagenService(directorio.toString());

        String primero = servicio.guardar(imagen("image/png", new byte[] {1}));
        String segundo = servicio.guardar(imagen("image/png", new byte[] {1}));

        assertNotEquals(primero, segundo);
    }

    @Test
    void rechazaArchivoVacioONulo() {
        ImagenService servicio = new ImagenService(directorio.toString());

        assertThrows(IllegalArgumentException.class, () -> servicio.guardar(imagen("image/png", new byte[0])));
        assertThrows(IllegalArgumentException.class, () -> servicio.guardar(null));
    }

    @Test
    void rechazaFormatosQueNoSeAnunciaronComoPermitidos() {
        ImagenService servicio = new ImagenService(directorio.toString());

        assertThrows(IllegalArgumentException.class, () -> servicio.guardar(imagen("image/gif", new byte[] {1})));
        assertThrows(IllegalArgumentException.class, () -> servicio.guardar(imagen("image/svg+xml", new byte[] {1})));
    }

    @Test
    void cargarUnaImagenQueNoExisteLanzaNoEncontrado() {
        ImagenService servicio = new ImagenService(directorio.toString());

        assertThrows(EntityNotFoundException.class,
                () -> servicio.cargar("123e4567-e89b-12d3-a456-426614174000.png"));
    }

    @Test
    void cargarSoloAceptaNombresGeneradosPorElServicio() throws IOException {
        ImagenService servicio = new ImagenService(directorio.toString());
        Files.writeString(directorio.resolve("secreto.txt"), "no debe salir");

        assertThrows(EntityNotFoundException.class, () -> servicio.cargar("secreto.txt"));
        assertThrows(EntityNotFoundException.class, () -> servicio.cargar("../secreto.txt"));
        assertThrows(EntityNotFoundException.class, () -> servicio.cargar("..%2Fsecreto.txt"));
    }

    @Test
    void tipoDeContenidoSeDeduceDeLaExtension() {
        ImagenService servicio = new ImagenService(directorio.toString());

        assertEquals("image/png", servicio.tipoContenido("a.png"));
        assertEquals("image/webp", servicio.tipoContenido("a.webp"));
        assertEquals("image/jpeg", servicio.tipoContenido("a.jpg"));
    }
}
