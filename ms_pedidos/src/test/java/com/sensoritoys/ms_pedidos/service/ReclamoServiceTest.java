package com.sensoritoys.ms_pedidos.service;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;

import com.sensoritoys.ms_pedidos.dto.ReclamoRequestDTO;
import com.sensoritoys.ms_pedidos.model.EstadoReclamo;
import com.sensoritoys.ms_pedidos.model.MotivoReclamo;
import com.sensoritoys.ms_pedidos.model.Pedido;
import com.sensoritoys.ms_pedidos.model.Reclamo;
import com.sensoritoys.ms_pedidos.repository.PedidoRepository;
import com.sensoritoys.ms_pedidos.repository.ReclamoRepository;

import jakarta.persistence.EntityNotFoundException;

@ExtendWith(MockitoExtension.class)
class ReclamoServiceTest {

    private static final String DESCRIPCION_VALIDA = "El producto llegó roto";

    @Mock
    private ReclamoRepository reclamoRepository;

    @Mock
    private PedidoRepository pedidoRepository;

    @InjectMocks
    private ReclamoService reclamoService;

    private ReclamoRequestDTO solicitud(Long usuarioId, Long pedidoId, MotivoReclamo motivo, String descripcion) {
        return new ReclamoRequestDTO(usuarioId, pedidoId, motivo, descripcion);
    }

    private void guardarDevuelveLoRecibido() {
        when(reclamoRepository.save(any(Reclamo.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void reclamoNuevoNaceConEstadoPendienteYFecha() {
        guardarDevuelveLoRecibido();

        Reclamo reclamo = reclamoService.crearReclamo(
                solicitud(1L, null, MotivoReclamo.PRODUCTO_DEFECTUOSO, DESCRIPCION_VALIDA));

        assertEquals(EstadoReclamo.PENDIENTE, reclamo.getEstado());
        assertNotNull(reclamo.getFechaCreacion());
        assertEquals(1L, reclamo.getUsuarioId());
        assertEquals(MotivoReclamo.PRODUCTO_DEFECTUOSO, reclamo.getMotivo());
        assertNull(reclamo.getPedidoId());
    }

    @Test
    void laDescripcionSeGuardaSinEspaciosAlRededor() {
        guardarDevuelveLoRecibido();

        Reclamo reclamo = reclamoService.crearReclamo(
                solicitud(1L, null, MotivoReclamo.OTRO, "   " + DESCRIPCION_VALIDA + "  "));

        assertEquals(DESCRIPCION_VALIDA, reclamo.getDescripcion());
    }

    @Test
    void exigeUsuarioYMotivo() {
        assertThrows(IllegalArgumentException.class,
                () -> reclamoService.crearReclamo(solicitud(null, null, MotivoReclamo.OTRO, DESCRIPCION_VALIDA)));
        assertThrows(IllegalArgumentException.class,
                () -> reclamoService.crearReclamo(solicitud(1L, null, null, DESCRIPCION_VALIDA)));

        verifyNoInteractions(reclamoRepository);
    }

    @Test
    void descripcionDeNueveCaracteresSeRechazaYDeDiezSeAcepta() {
        guardarDevuelveLoRecibido();

        assertThrows(IllegalArgumentException.class,
                () -> reclamoService.crearReclamo(solicitud(1L, null, MotivoReclamo.OTRO, "123456789")));
        assertEquals("1234567890",
                reclamoService.crearReclamo(solicitud(1L, null, MotivoReclamo.OTRO, "1234567890")).getDescripcion());
    }

    @Test
    void losEspaciosNoCuentanParaElLargoMinimo() {
        assertThrows(IllegalArgumentException.class,
                () -> reclamoService.crearReclamo(solicitud(1L, null, MotivoReclamo.OTRO, "   corto      ")));
        assertThrows(IllegalArgumentException.class,
                () -> reclamoService.crearReclamo(solicitud(1L, null, MotivoReclamo.OTRO, null)));

        verify(reclamoRepository, never()).save(any(Reclamo.class));
    }

    @Test
    void descripcionDeMilUnCaracteresSeRechazaYDeMilSeAcepta() {
        guardarDevuelveLoRecibido();

        assertThrows(IllegalArgumentException.class,
                () -> reclamoService.crearReclamo(solicitud(1L, null, MotivoReclamo.OTRO, "a".repeat(1001))));
        assertEquals(1000,
                reclamoService.crearReclamo(solicitud(1L, null, MotivoReclamo.OTRO, "a".repeat(1000)))
                        .getDescripcion().length());
    }

    @Test
    void reclamoSobreUnPedidoPropioSeAcepta() {
        guardarDevuelveLoRecibido();
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(new Pedido(5L, 1L, null, null, List.of())));

        Reclamo reclamo = reclamoService.crearReclamo(
                solicitud(1L, 5L, MotivoReclamo.RETRASO, DESCRIPCION_VALIDA));

        assertEquals(5L, reclamo.getPedidoId());
    }

    @Test
    void noSePuedeReclamarSobreElPedidoDeOtroUsuario() {
        when(pedidoRepository.findById(5L)).thenReturn(Optional.of(new Pedido(5L, 2L, null, null, List.of())));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> reclamoService.crearReclamo(solicitud(1L, 5L, MotivoReclamo.REEMBOLSO, DESCRIPCION_VALIDA)));

        assertEquals("El pedido no pertenece al usuario", error.getMessage());
        verify(reclamoRepository, never()).save(any(Reclamo.class));
    }

    @Test
    void reclamoSobrePedidoInexistenteLanzaNoEncontrado() {
        when(pedidoRepository.findById(404L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> reclamoService.crearReclamo(solicitud(1L, 404L, MotivoReclamo.RETRASO, DESCRIPCION_VALIDA)));

        verify(reclamoRepository, never()).save(any(Reclamo.class));
    }

    @Test
    void listarUsaElOrdenDelRepositorioParaMostrarLosMasNuevosPrimero() {
        List<Reclamo> reclamos = List.of(new Reclamo(), new Reclamo());
        when(reclamoRepository.findAllByOrderByIdDesc()).thenReturn(reclamos);

        assertEquals(reclamos, reclamoService.listarReclamos());
    }

    @Test
    void listarPorUsuarioSoloPideLosReclamosDeEseUsuario() {
        List<Reclamo> reclamos = List.of(new Reclamo());
        when(reclamoRepository.findByUsuarioIdOrderByIdDesc(7L)).thenReturn(reclamos);

        assertEquals(reclamos, reclamoService.listarPorUsuario(7L));
        verify(reclamoRepository, never()).findAllByOrderByIdDesc();
    }

    @Test
    void actualizarEstadoCambiaSoloElEstado() {
        Reclamo existente = new Reclamo();
        existente.setId(3L);
        existente.setDescripcion(DESCRIPCION_VALIDA);
        existente.setEstado(EstadoReclamo.PENDIENTE);
        when(reclamoRepository.findById(3L)).thenReturn(Optional.of(existente));
        when(reclamoRepository.save(existente)).thenReturn(existente);

        Reclamo resultado = reclamoService.actualizarEstado(3L, EstadoReclamo.RESUELTO);

        assertEquals(EstadoReclamo.RESUELTO, resultado.getEstado());
        assertEquals(DESCRIPCION_VALIDA, resultado.getDescripcion());
    }

    @Test
    void actualizarEstadoNuloSeRechazaSinConsultarLaBase() {
        assertThrows(IllegalArgumentException.class, () -> reclamoService.actualizarEstado(3L, null));

        verifyNoInteractions(reclamoRepository);
    }

    @Test
    void actualizarEstadoDeReclamoInexistenteLanzaNoEncontrado() {
        when(reclamoRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> reclamoService.actualizarEstado(99L, EstadoReclamo.EN_REVISION));

        verify(reclamoRepository, never()).save(any(Reclamo.class));
    }
}
