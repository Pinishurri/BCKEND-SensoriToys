package com.sensoritoys.ms_productos.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sensoritoys.ms_productos.dto.StockDashboardDTO;
import com.sensoritoys.ms_productos.model.Categoria;
import com.sensoritoys.ms_productos.model.Producto;
import com.sensoritoys.ms_productos.repository.CategoriaRepository;
import com.sensoritoys.ms_productos.repository.ProductoRepository;

import jakarta.persistence.EntityNotFoundException;

@ExtendWith(MockitoExtension.class)
class ProductoServiceReglasTest {

    @Mock
    private ProductoRepository productoRepository;

    @Mock
    private CategoriaRepository categoriaRepository;

    @InjectMocks
    private ProductoService productoService;

    private Producto producto(Long id, String nombre, String precio, Integer stock) {
        Producto producto = new Producto();
        producto.setId(id);
        producto.setNombre(nombre);
        producto.setPrecio(precio == null ? null : new BigDecimal(precio));
        producto.setStock(stock);
        return producto;
    }

    @Test
    void descontarStockRestaExactamenteLaCantidadPedidaYGuarda() {
        Producto existente = producto(1L, "Mordedor", "6990", 10);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(productoRepository.save(existente)).thenReturn(existente);

        Producto resultado = productoService.actualizarStock(1L, 3);

        assertEquals(7, resultado.getStock());
        verify(productoRepository).save(existente);
    }

    @Test
    void descontarTodoElStockDisponibleEsPosibleYDejaEnCero() {
        Producto existente = producto(1L, "Mordedor", "6990", 4);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(productoRepository.save(existente)).thenReturn(existente);

        assertEquals(0, productoService.actualizarStock(1L, 4).getStock());
    }

    @Test
    void descontarMasDelStockNoModificaNiGuardaElProducto() {
        Producto existente = producto(1L, "Mordedor", "6990", 3);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(existente));

        assertThrows(IllegalArgumentException.class, () -> productoService.actualizarStock(1L, 4));

        assertEquals(3, existente.getStock());
        verify(productoRepository, never()).save(any(Producto.class));
    }

    @Test
    void descontarCantidadNulaONegativaSeRechazaSinConsultarLaBase() {
        assertThrows(IllegalArgumentException.class, () -> productoService.actualizarStock(1L, null));
        assertThrows(IllegalArgumentException.class, () -> productoService.actualizarStock(1L, -2));

        verify(productoRepository, never()).findById(any());
    }

    @Test
    void guardarIgnoraElIdEnviadoParaNoSobrescribirOtroProducto() {
        Producto entrante = producto(500L, "Mordedor", "6990", 10);
        when(productoRepository.save(any(Producto.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Producto guardado = productoService.guardarProducto(entrante);

        assertNull(guardado.getId());
    }

    @Test
    void guardarRespetaQueElProductoVengaInactivo() {
        Producto entrante = producto(null, "Mordedor", "6990", 10);
        entrante.setActivo(false);
        when(productoRepository.save(any(Producto.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertFalse(productoService.guardarProducto(entrante).getActivo());
    }

    @Test
    void guardarUsaLaCategoriaDeLaBaseYNoLaEnviadaPorElCliente() {
        Categoria enviada = new Categoria(1L, "nombre-falso", null);
        Categoria real = new Categoria(1L, "Táctil", "Texturas");
        Producto entrante = producto(null, "Mordedor", "6990", 10);
        entrante.setCategoria(enviada);
        when(categoriaRepository.findById(1L)).thenReturn(Optional.of(real));
        when(productoRepository.save(any(Producto.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Producto guardado = productoService.guardarProducto(entrante);

        assertSame(real, guardado.getCategoria());
    }

    @Test
    void guardarSinCategoriaEsValido() {
        Producto entrante = producto(null, "Mordedor", "6990", 10);
        when(productoRepository.save(any(Producto.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertNull(productoService.guardarProducto(entrante).getCategoria());
    }

    @Test
    void guardarRechazaDatosInvalidosYNoGuarda() {
        assertThrows(IllegalArgumentException.class, () -> productoService.guardarProducto(producto(null, " ", "100", 1)));
        assertThrows(IllegalArgumentException.class, () -> productoService.guardarProducto(producto(null, null, "100", 1)));
        assertThrows(IllegalArgumentException.class, () -> productoService.guardarProducto(producto(null, "A", null, 1)));
        assertThrows(IllegalArgumentException.class, () -> productoService.guardarProducto(producto(null, "A", "-5", 1)));
        assertThrows(IllegalArgumentException.class, () -> productoService.guardarProducto(producto(null, "A", "100", null)));
        assertThrows(IllegalArgumentException.class, () -> productoService.guardarProducto(producto(null, "A", "100", -1)));

        verify(productoRepository, never()).save(any(Producto.class));
    }

    @Test
    void guardarAceptaStockCeroPeroNoPrecioCero() {
        when(productoRepository.save(any(Producto.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertEquals(0, productoService.guardarProducto(producto(null, "Agotado", "100", 0)).getStock());
        assertThrows(IllegalArgumentException.class,
                () -> productoService.guardarProducto(producto(null, "Gratis", "0", 5)));
    }

    @Test
    void actualizarPuedeDesactivarSiSeEnviaActivoFalse() {
        Producto existente = producto(1L, "Mordedor", "6990", 10);
        existente.setActivo(true);
        Producto datos = producto(null, "Mordedor", "6990", 10);
        datos.setActivo(false);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(productoRepository.save(existente)).thenReturn(existente);

        assertFalse(productoService.actualizarProducto(1L, datos).getActivo());
    }

    @Test
    void actualizarConDatosInvalidosNoGuardaYNoCambiaElProducto() {
        Producto existente = producto(1L, "Mordedor", "6990", 10);
        when(productoRepository.findById(1L)).thenReturn(Optional.of(existente));

        assertThrows(IllegalArgumentException.class,
                () -> productoService.actualizarProducto(1L, producto(null, "Nuevo nombre", "0", 10)));

        assertEquals("Mordedor", existente.getNombre());
        verify(productoRepository, never()).save(any(Producto.class));
    }

    @Test
    void actualizarConCategoriaInexistenteLanzaNoEncontrado() {
        Producto existente = producto(1L, "Mordedor", "6990", 10);
        Producto datos = producto(null, "Mordedor", "6990", 10);
        datos.setCategoria(new Categoria(99L, null, null));
        when(productoRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(categoriaRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> productoService.actualizarProducto(1L, datos));
    }

    @Test
    void desactivarProductoInexistenteLanzaNoEncontrado() {
        when(productoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> productoService.desactivarProducto(99L));

        verify(productoRepository, never()).save(any(Producto.class));
    }

    @Test
    void elCatalogoPublicoSoloPideProductosActivos() {
        List<Producto> activos = List.of(producto(1L, "Mordedor", "6990", 10));
        when(productoRepository.findByActivoTrue()).thenReturn(activos);

        assertEquals(activos, productoService.listarProductos());
        verify(productoRepository, never()).findAll();
    }

    @Test
    void obtenerPorIdSoloBuscaEntreLosActivos() {
        when(productoRepository.findByIdAndActivoTrue(1L)).thenReturn(Optional.empty());

        assertTrue(productoService.obtenerPorId(1L).isEmpty());
        verify(productoRepository, never()).findById(any());
    }

    @Test
    void dashboardMarcaAlertaDesdeCincoUnidadesHaciaAbajo() {
        when(productoRepository.findAll()).thenReturn(List.of(
                producto(1L, "Cero", "100", 0),
                producto(2L, "Cinco", "100", 5),
                producto(3L, "Seis", "100", 6)));

        List<StockDashboardDTO> resultado = productoService.obtenerDashboardStock();

        assertTrue(resultado.get(0).getAlertaStockBajo());
        assertTrue(resultado.get(1).getAlertaStockBajo());
        assertFalse(resultado.get(2).getAlertaStockBajo());
        assertEquals(5, resultado.get(1).getStockDisponible());
        assertEquals(2L, resultado.get(1).getProductoId());
    }
}
