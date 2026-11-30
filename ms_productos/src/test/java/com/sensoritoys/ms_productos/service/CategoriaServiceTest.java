package com.sensoritoys.ms_productos.service;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sensoritoys.ms_productos.exception.OperacionNoPermitidaException;
import com.sensoritoys.ms_productos.model.Categoria;
import com.sensoritoys.ms_productos.repository.CategoriaRepository;
import com.sensoritoys.ms_productos.repository.ProductoRepository;

import jakarta.persistence.EntityNotFoundException;

@ExtendWith(MockitoExtension.class)
class CategoriaServiceTest {

    @Mock
    private CategoriaRepository categoriaRepository;

    @Mock
    private ProductoRepository productoRepository;

    @InjectMocks
    private CategoriaService categoriaService;

    @Test
    void listarDevuelveTodasLasCategorias() {
        List<Categoria> categorias = List.of(new Categoria(1L, "Táctil", null), new Categoria(2L, "Visual", null));
        when(categoriaRepository.findAll()).thenReturn(categorias);

        assertEquals(categorias, categoriaService.listarCategorias());
    }

    @Test
    void guardarRecortaElNombreYIgnoraUnIdEnviadoPorElCliente() {
        Categoria entrante = new Categoria(55L, "  Motricidad ", "Coordinación");
        when(categoriaRepository.findByNombreIgnoreCase("Motricidad")).thenReturn(Optional.empty());
        when(categoriaRepository.save(any(Categoria.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Categoria guardada = categoriaService.guardarCategoria(entrante);

        assertEquals("Motricidad", guardada.getNombre());
        assertEquals("Coordinación", guardada.getDescripcion());
        assertNull(guardada.getId());
    }

    @Test
    void guardarRechazaNombreVacioONulo() {
        assertThrows(IllegalArgumentException.class,
                () -> categoriaService.guardarCategoria(new Categoria(null, "   ", null)));
        assertThrows(IllegalArgumentException.class,
                () -> categoriaService.guardarCategoria(new Categoria(null, null, null)));

        verify(categoriaRepository, never()).save(any(Categoria.class));
    }

    @Test
    void guardarRechazaNombreRepetidoSinImportarMayusculas() {
        when(categoriaRepository.findByNombreIgnoreCase("TÁCTIL"))
                .thenReturn(Optional.of(new Categoria(1L, "Táctil", null)));

        OperacionNoPermitidaException error = assertThrows(OperacionNoPermitidaException.class,
                () -> categoriaService.guardarCategoria(new Categoria(null, "TÁCTIL", null)));

        assertEquals("Ya existe una categoría con ese nombre", error.getMessage());
        verify(categoriaRepository, never()).save(any(Categoria.class));
    }

    @Test
    void actualizarCambiaNombreYDescripcion() {
        Categoria existente = new Categoria(1L, "Táctil", "vieja");
        when(categoriaRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(categoriaRepository.findByNombreIgnoreCase("Sensorial")).thenReturn(Optional.empty());
        when(categoriaRepository.save(existente)).thenReturn(existente);

        Categoria resultado = categoriaService.actualizarCategoria(1L, new Categoria(null, " Sensorial ", "nueva"));

        assertEquals("Sensorial", resultado.getNombre());
        assertEquals("nueva", resultado.getDescripcion());
    }

    @Test
    void actualizarPermiteConservarElMismoNombre() {
        Categoria existente = new Categoria(1L, "Táctil", "vieja");
        when(categoriaRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(categoriaRepository.findByNombreIgnoreCase("Táctil")).thenReturn(Optional.of(existente));
        when(categoriaRepository.save(existente)).thenReturn(existente);

        Categoria resultado = categoriaService.actualizarCategoria(1L, new Categoria(null, "Táctil", "nueva"));

        assertEquals("nueva", resultado.getDescripcion());
    }

    @Test
    void actualizarRechazaElNombreDeOtraCategoria() {
        Categoria existente = new Categoria(1L, "Táctil", null);
        when(categoriaRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(categoriaRepository.findByNombreIgnoreCase("Visual"))
                .thenReturn(Optional.of(new Categoria(2L, "Visual", null)));

        assertThrows(OperacionNoPermitidaException.class,
                () -> categoriaService.actualizarCategoria(1L, new Categoria(null, "Visual", null)));

        assertEquals("Táctil", existente.getNombre());
        verify(categoriaRepository, never()).save(any(Categoria.class));
    }

    @Test
    void actualizarCategoriaInexistenteLanzaNoEncontrado() {
        when(categoriaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> categoriaService.actualizarCategoria(99L, new Categoria(null, "Visual", null)));
    }

    @Test
    void actualizarConNombreVacioLanzaSolicitudInvalida() {
        when(categoriaRepository.findById(1L)).thenReturn(Optional.of(new Categoria(1L, "Táctil", null)));

        assertThrows(IllegalArgumentException.class,
                () -> categoriaService.actualizarCategoria(1L, new Categoria(null, " ", null)));
    }

    @Test
    void eliminarCategoriaSinProductosLaBorra() {
        when(categoriaRepository.existsById(1L)).thenReturn(true);
        when(productoRepository.existsByCategoriaId(1L)).thenReturn(false);

        categoriaService.eliminarCategoria(1L);

        verify(categoriaRepository).deleteById(1L);
    }

    @Test
    void eliminarCategoriaConProductosAsociadosNoLaBorra() {
        when(categoriaRepository.existsById(1L)).thenReturn(true);
        when(productoRepository.existsByCategoriaId(1L)).thenReturn(true);

        OperacionNoPermitidaException error = assertThrows(OperacionNoPermitidaException.class,
                () -> categoriaService.eliminarCategoria(1L));

        assertEquals("No se puede eliminar una categoría con productos asociados", error.getMessage());
        verify(categoriaRepository, never()).deleteById(1L);
    }

    @Test
    void eliminarCategoriaInexistenteLanzaNoEncontrado() {
        when(categoriaRepository.existsById(99L)).thenReturn(false);

        assertThrows(EntityNotFoundException.class, () -> categoriaService.eliminarCategoria(99L));

        verify(categoriaRepository, never()).deleteById(99L);
    }
}
