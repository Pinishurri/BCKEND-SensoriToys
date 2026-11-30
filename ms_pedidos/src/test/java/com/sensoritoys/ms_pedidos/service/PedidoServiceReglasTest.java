package com.sensoritoys.ms_pedidos.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestTemplate;

import com.sensoritoys.ms_pedidos.dto.UsuarioDTO;
import com.sensoritoys.ms_pedidos.dto.VentaDashboardDTO;
import com.sensoritoys.ms_pedidos.model.DetallePedido;
import com.sensoritoys.ms_pedidos.model.Pedido;
import com.sensoritoys.ms_pedidos.repository.PedidoRepository;

@ExtendWith(MockitoExtension.class)
class PedidoServiceReglasTest {

    @Mock
    private PedidoRepository pedidoRepository;

    @Mock
    private RestTemplate restTemplate;

    @InjectMocks
    private PedidoService pedidoService;

    private DetallePedido detalle(Long productoId, Integer cantidad, String precio) {
        return new DetallePedido(null, productoId, cantidad, precio == null ? null : new BigDecimal(precio));
    }

    private Pedido pedidoGuardado(Long usuarioId, DetallePedido... detalles) {
        Pedido pedido = new Pedido(null, usuarioId, null, null, List.of(detalles));
        when(pedidoRepository.save(any(Pedido.class))).thenAnswer(invocation -> invocation.getArgument(0));
        return pedidoService.crearPedido(pedido);
    }

    @Test
    void totalEsLaSumaDeCantidadPorPrecioDeCadaDetalle() {
        Pedido resultado = pedidoGuardado(1L,
                detalle(10L, 2, "6990"),
                detalle(11L, 1, "24990"),
                detalle(12L, 3, "4990.50"));

        assertEquals(0, new BigDecimal("53941.50").compareTo(resultado.getTotal()));
    }

    @Test
    void totalNoPierdeDecimalesAlMultiplicar() {
        Pedido resultado = pedidoGuardado(1L, detalle(10L, 3, "0.10"));

        assertEquals(0, new BigDecimal("0.30").compareTo(resultado.getTotal()));
    }

    @Test
    void elPedidoSeGuardaConElUsuarioFechaYTotalCalculados() {
        LocalDateTime antes = LocalDateTime.now().minusSeconds(1);
        pedidoGuardado(9L, detalle(10L, 2, "50"));

        ArgumentCaptor<Pedido> captor = ArgumentCaptor.forClass(Pedido.class);
        verify(pedidoRepository).save(captor.capture());
        Pedido enviado = captor.getValue();

        assertEquals(9L, enviado.getUsuarioId());
        assertEquals(0, new BigDecimal("100").compareTo(enviado.getTotal()));
        assertNotNull(enviado.getFechaCreacion());
        assertTrue(enviado.getFechaCreacion().isAfter(antes));
    }

    @Test
    void ignoraElTotalYLaFechaQueEnvieElCliente() {
        Pedido pedido = new Pedido(77L, 1L, LocalDateTime.of(2000, 1, 1, 0, 0), new BigDecimal("1"),
                List.of(detalle(10L, 2, "50")));
        when(pedidoRepository.save(any(Pedido.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Pedido resultado = pedidoService.crearPedido(pedido);

        assertEquals(0, new BigDecimal("100").compareTo(resultado.getTotal()));
        assertTrue(resultado.getFechaCreacion().getYear() > 2000);
        assertNull(resultado.getId());
    }

    @Test
    void ignoraLosIdsDeDetalleEnviadosPorElCliente() {
        DetallePedido conId = new DetallePedido(500L, 10L, 1, new BigDecimal("100"));

        Pedido resultado = pedidoGuardado(1L, conId);

        assertNull(resultado.getDetalles().get(0).getId());
    }

    @Test
    void exigeUsuario() {
        Pedido sinUsuario = new Pedido(null, null, null, null, List.of(detalle(10L, 1, "100")));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> pedidoService.crearPedido(sinUsuario));

        assertEquals("El usuarioId es obligatorio", error.getMessage());
        verifyNoInteractions(pedidoRepository);
    }

    @Test
    void exigeAlMenosUnDetalle() {
        assertThrows(IllegalArgumentException.class,
                () -> pedidoService.crearPedido(new Pedido(null, 1L, null, null, null)));
        assertThrows(IllegalArgumentException.class,
                () -> pedidoService.crearPedido(new Pedido(null, 1L, null, null, List.of())));

        verifyNoInteractions(pedidoRepository);
    }

    @Test
    void rechazaDetallesConCantidadCeroNegativaONula() {
        assertThrows(IllegalArgumentException.class,
                () -> pedidoService.crearPedido(new Pedido(null, 1L, null, null, List.of(detalle(10L, 0, "100")))));
        assertThrows(IllegalArgumentException.class,
                () -> pedidoService.crearPedido(new Pedido(null, 1L, null, null, List.of(detalle(10L, -1, "100")))));
        assertThrows(IllegalArgumentException.class,
                () -> pedidoService.crearPedido(new Pedido(null, 1L, null, null, List.of(detalle(10L, null, "100")))));

        verify(pedidoRepository, never()).save(any(Pedido.class));
    }

    @Test
    void rechazaDetallesSinPrecio() {
        assertThrows(IllegalArgumentException.class,
                () -> pedidoService.crearPedido(new Pedido(null, 1L, null, null, List.of(detalle(10L, 1, null)))));

        verify(pedidoRepository, never()).save(any(Pedido.class));
    }

    @Test
    void unDetalleInvalidoAnulaTodoElPedidoAunqueLosOtrosSeanValidos() {
        Pedido mixto = new Pedido(null, 1L, null, null, List.of(detalle(10L, 1, "100"), detalle(11L, 0, "100")));

        assertThrows(IllegalArgumentException.class, () -> pedidoService.crearPedido(mixto));

        verify(pedidoRepository, never()).save(any(Pedido.class));
    }

    @Test
    void obtenerPorIdDevuelveVacioSiNoExiste() {
        when(pedidoRepository.findById(99L)).thenReturn(Optional.empty());

        assertTrue(pedidoService.obtenerPorId(99L).isEmpty());
    }

    @Test
    void listarPorUsuarioPideSoloLosPedidosDeEseUsuario() {
        List<Pedido> pedidos = List.of(new Pedido());
        when(pedidoRepository.findByUsuarioIdOrderByIdDesc(5L)).thenReturn(pedidos);

        assertEquals(pedidos, pedidoService.listarPedidosPorUsuario(5L));
        verify(pedidoRepository, never()).findAll();
    }

    @Test
    void dashboardConsultaUnaSolaVezElNombreDeCadaUsuario() {
        UsuarioDTO ana = new UsuarioDTO();
        ana.setNombre("Ana");
        LocalDateTime fecha = LocalDateTime.of(2026, 11, 1, 12, 0);
        when(pedidoRepository.findAll()).thenReturn(List.of(
                new Pedido(1L, 10L, fecha, new BigDecimal("100"), List.of()),
                new Pedido(2L, 10L, fecha, new BigDecimal("200"), List.of())));
        when(restTemplate.getForObject(anyString(), eq(UsuarioDTO.class), eq(10L))).thenReturn(ana);

        List<VentaDashboardDTO> resultado = pedidoService.obtenerDashboardVentas();

        assertEquals(2, resultado.size());
        assertEquals("Ana", resultado.get(0).getNombreUsuario());
        assertEquals("Ana", resultado.get(1).getNombreUsuario());
        assertEquals("COMPLETADA", resultado.get(0).getEstadoVenta());
        verify(restTemplate, times(1)).getForObject(anyString(), eq(UsuarioDTO.class), eq(10L));
    }

    @Test
    void dashboardMuestraUsuarioNoDisponibleSiLaRespuestaVieneVaciaOSinNombre() {
        UsuarioDTO sinNombre = new UsuarioDTO();
        when(pedidoRepository.findAll()).thenReturn(List.of(
                new Pedido(1L, 10L, LocalDateTime.now(), BigDecimal.TEN, List.of()),
                new Pedido(2L, 20L, LocalDateTime.now(), BigDecimal.TEN, List.of())));
        when(restTemplate.getForObject(anyString(), eq(UsuarioDTO.class), eq(10L))).thenReturn(null);
        when(restTemplate.getForObject(anyString(), eq(UsuarioDTO.class), eq(20L))).thenReturn(sinNombre);

        List<VentaDashboardDTO> resultado = pedidoService.obtenerDashboardVentas();

        assertEquals("Usuario no disponible", resultado.get(0).getNombreUsuario());
        assertEquals("Usuario no disponible", resultado.get(1).getNombreUsuario());
    }

    @Test
    void dashboardSinPedidosNoLlamaAlServicioDeUsuarios() {
        when(pedidoRepository.findAll()).thenReturn(List.of());

        assertTrue(pedidoService.obtenerDashboardVentas().isEmpty());
        verifyNoInteractions(restTemplate);
    }
}
