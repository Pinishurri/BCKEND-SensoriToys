package com.sensoritoys.ms_usuarios.service;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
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
import org.springframework.security.crypto.password.PasswordEncoder;

import com.sensoritoys.ms_usuarios.config.JwtUtil;
import com.sensoritoys.ms_usuarios.dto.LoginResponseDTO;
import com.sensoritoys.ms_usuarios.dto.UsuarioRequestDTO;
import com.sensoritoys.ms_usuarios.exception.CredencialesInvalidasException;
import com.sensoritoys.ms_usuarios.exception.EmailYaRegistradoException;
import com.sensoritoys.ms_usuarios.model.EstadoUsuario;
import com.sensoritoys.ms_usuarios.model.NombreRol;
import com.sensoritoys.ms_usuarios.model.Rol;
import com.sensoritoys.ms_usuarios.model.Usuario;
import com.sensoritoys.ms_usuarios.repository.RolRepository;
import com.sensoritoys.ms_usuarios.repository.UsuarioRepository;

import jakarta.persistence.EntityNotFoundException;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceGestionTest {

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private RolRepository rolRepository;

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UsuarioService usuarioService;

    private Usuario usuarioExistente(EstadoUsuario estado) {
        return new Usuario(1L, "Ana", "ana@test.com", "hash-viejo", "Calle 1", "ref-001", estado, null,
                new Rol(2L, NombreRol.CLIENTE));
    }

    private UsuarioRequestDTO cambios(String nombre, String email, String contrasenia) {
        return new UsuarioRequestDTO(nombre, email, contrasenia, "Calle 2", "ref-002");
    }

    @Test
    void registrarRecortaNombreYApellidoYGuardaReferenciaDePago() {
        when(usuarioRepository.findByEmail("ana@test.com")).thenReturn(Optional.empty());
        when(rolRepository.findByNombre(NombreRol.CLIENTE)).thenReturn(Optional.of(new Rol(2L, NombreRol.CLIENTE)));
        when(passwordEncoder.encode("clave123")).thenReturn("hash");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        UsuarioRequestDTO datos = cambios("  Ana  ", "ana@test.com", "clave123");
        datos.setApellido("  López ");

        Usuario guardado = usuarioService.registrarUsuario(datos);

        assertEquals("Ana", guardado.getNombre());
        assertEquals("López", guardado.getApellido());
        assertEquals("ref-002", guardado.getReferenciaPago());
        assertEquals("Calle 2", guardado.getDireccionEnvio());
    }

    @Test
    void registrarSinNombreNoTocaLaBaseDeDatos() {
        assertThrows(IllegalArgumentException.class,
                () -> usuarioService.registrarUsuario(cambios("  ", "ana@test.com", "clave123")));

        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void registrarFallaSiNoExisteElRolCliente() {
        when(usuarioRepository.findByEmail("ana@test.com")).thenReturn(Optional.empty());
        when(rolRepository.findByNombre(NombreRol.CLIENTE)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> usuarioService.registrarUsuario(cambios("Ana", "ana@test.com", "clave123")));

        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void actualizarCambiaLosDatosYConservaLaContraseniaSiNoSeEnvia() {
        Usuario existente = usuarioExistente(EstadoUsuario.ACTIVO);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Usuario resultado = usuarioService.actualizarUsuario(1L, cambios("  Ana María ", "ana@test.com", null));

        assertEquals("Ana María", resultado.getNombre());
        assertEquals("Calle 2", resultado.getDireccionEnvio());
        assertEquals("hash-viejo", resultado.getContraseniaHash());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void actualizarConContraseniaEnBlancoNoLaCambia() {
        Usuario existente = usuarioExistente(EstadoUsuario.ACTIVO);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Usuario resultado = usuarioService.actualizarUsuario(1L, cambios("Ana", "ana@test.com", "   "));

        assertEquals("hash-viejo", resultado.getContraseniaHash());
        verifyNoInteractions(passwordEncoder);
    }

    @Test
    void actualizarConContraseniaNuevaLaGuardaHasheada() {
        Usuario existente = usuarioExistente(EstadoUsuario.ACTIVO);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(passwordEncoder.encode("nueva1234")).thenReturn("hash-nuevo");
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Usuario resultado = usuarioService.actualizarUsuario(1L, cambios("Ana", "ana@test.com", "nueva1234"));

        assertEquals("hash-nuevo", resultado.getContraseniaHash());
    }

    @Test
    void actualizarPermiteConservarElPropioCorreoSinReportarConflicto() {
        Usuario existente = usuarioExistente(EstadoUsuario.ACTIVO);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Usuario resultado = usuarioService.actualizarUsuario(1L, cambios("Ana", " ANA@test.com ", null));

        assertEquals("ana@test.com", resultado.getEmail());
        verify(usuarioRepository, never()).findByEmail(any());
    }

    @Test
    void actualizarNoPermiteTomarElCorreoDeOtroUsuario() {
        Usuario existente = usuarioExistente(EstadoUsuario.ACTIVO);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(usuarioRepository.findByEmail("pedro@test.com")).thenReturn(Optional.of(new Usuario()));

        assertThrows(EmailYaRegistradoException.class,
                () -> usuarioService.actualizarUsuario(1L, cambios("Ana", "pedro@test.com", null)));

        assertEquals("ana@test.com", existente.getEmail());
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void actualizarPermiteCambiarAUnCorreoLibre() {
        Usuario existente = usuarioExistente(EstadoUsuario.ACTIVO);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(existente));
        when(usuarioRepository.findByEmail("nuevo@test.com")).thenReturn(Optional.empty());
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Usuario resultado = usuarioService.actualizarUsuario(1L, cambios("Ana", "nuevo@test.com", null));

        assertEquals("nuevo@test.com", resultado.getEmail());
    }

    @Test
    void actualizarConDatosInvalidosNoConsultaNiGuarda() {
        assertThrows(IllegalArgumentException.class,
                () -> usuarioService.actualizarUsuario(1L, cambios("", "ana@test.com", null)));
        assertThrows(IllegalArgumentException.class,
                () -> usuarioService.actualizarUsuario(1L, cambios("Ana", "sin-arroba", null)));

        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void desactivarUsuarioInexistenteLanzaNoEncontrado() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> usuarioService.desactivarUsuario(99L));

        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void activarUsuarioInactivoLoDejaActivo() {
        Usuario inactivo = usuarioExistente(EstadoUsuario.INACTIVO);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(inactivo));

        usuarioService.activarUsuario(1L);

        assertEquals(EstadoUsuario.ACTIVO, inactivo.getEstado());
        verify(usuarioRepository).save(inactivo);
    }

    @Test
    void activarUsuarioInexistenteLanzaNoEncontrado() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> usuarioService.activarUsuario(99L));

        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void asignarRolPorIdCambiaElRolDelUsuario() {
        Usuario usuario = usuarioExistente(EstadoUsuario.ACTIVO);
        Rol admin = new Rol(1L, NombreRol.ADMIN);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(rolRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(usuarioRepository.save(usuario)).thenReturn(usuario);

        Usuario resultado = usuarioService.asignarRol(1L, 1L);

        assertSame(admin, resultado.getRol());
    }

    @Test
    void asignarRolInexistenteNoModificaAlUsuario() {
        Usuario usuario = usuarioExistente(EstadoUsuario.ACTIVO);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(rolRepository.findById(77L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> usuarioService.asignarRol(1L, 77L));

        assertEquals(NombreRol.CLIENTE, usuario.getRol().getNombre());
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void asignarRolAUsuarioInexistenteLanzaNoEncontrado() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class, () -> usuarioService.asignarRol(99L, 1L));
    }

    @Test
    void asignarRolPorNombreCambiaElRol() {
        Usuario usuario = usuarioExistente(EstadoUsuario.ACTIVO);
        Rol admin = new Rol(1L, NombreRol.ADMIN);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(rolRepository.findByNombre(NombreRol.ADMIN)).thenReturn(Optional.of(admin));
        when(usuarioRepository.save(usuario)).thenReturn(usuario);

        Usuario resultado = usuarioService.asignarRol(1L, NombreRol.ADMIN);

        assertEquals(NombreRol.ADMIN, resultado.getRol().getNombre());
    }

    @Test
    void asignarRolPorNombreNuloLanzaSolicitudInvalida() {
        assertThrows(IllegalArgumentException.class, () -> usuarioService.asignarRol(1L, (NombreRol) null));

        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void cambiarContraseniaGuardaElHashDeLaNueva() {
        Usuario usuario = usuarioExistente(EstadoUsuario.ACTIVO);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("actual123", "hash-viejo")).thenReturn(true);
        when(passwordEncoder.encode("nueva1234")).thenReturn("hash-nuevo");

        usuarioService.cambiarContrasenia(1L, "actual123", "nueva1234");

        assertEquals("hash-nuevo", usuario.getContraseniaHash());
        verify(usuarioRepository).save(usuario);
    }

    @Test
    void cambiarContraseniaAceptaExactamenteOchoCaracteres() {
        Usuario usuario = usuarioExistente(EstadoUsuario.ACTIVO);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("actual123", "hash-viejo")).thenReturn(true);
        when(passwordEncoder.encode("12345678")).thenReturn("hash-nuevo");

        assertDoesNotThrow(() -> usuarioService.cambiarContrasenia(1L, "actual123", "12345678"));
    }

    @Test
    void cambiarContraseniaRechazaNuevaDeSieteCaracteres() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> usuarioService.cambiarContrasenia(1L, "actual123", "1234567"));

        assertEquals("La nueva contraseña debe tener al menos 8 caracteres", error.getMessage());
        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void cambiarContraseniaRechazaNuevaNula() {
        assertThrows(IllegalArgumentException.class,
                () -> usuarioService.cambiarContrasenia(1L, "actual123", null));
    }

    @Test
    void cambiarContraseniaExigeLaContraseniaActual() {
        assertThrows(IllegalArgumentException.class,
                () -> usuarioService.cambiarContrasenia(1L, null, "nueva1234"));
        assertThrows(IllegalArgumentException.class,
                () -> usuarioService.cambiarContrasenia(1L, "   ", "nueva1234"));

        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void cambiarContraseniaConActualIncorrectaNoModificaNada() {
        Usuario usuario = usuarioExistente(EstadoUsuario.ACTIVO);
        when(usuarioRepository.findById(1L)).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("equivocada", "hash-viejo")).thenReturn(false);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> usuarioService.cambiarContrasenia(1L, "equivocada", "nueva1234"));

        assertEquals("La contraseña actual no es correcta", error.getMessage());
        assertEquals("hash-viejo", usuario.getContraseniaHash());
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    void cambiarContraseniaDeUsuarioInexistenteLanzaNoEncontrado() {
        when(usuarioRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(EntityNotFoundException.class,
                () -> usuarioService.cambiarContrasenia(99L, "actual123", "nueva1234"));
    }

    @Test
    void iniciarSesionNormalizaElCorreoAntesDeBuscar() {
        Usuario usuario = usuarioExistente(EstadoUsuario.ACTIVO);
        when(usuarioRepository.findByEmail("ana@test.com")).thenReturn(Optional.of(usuario));
        when(passwordEncoder.matches("clave123", "hash-viejo")).thenReturn(true);
        when(jwtUtil.generarToken("ana@test.com", 1L, "CLIENTE")).thenReturn("token");

        LoginResponseDTO respuesta = usuarioService.iniciarSesion("  ANA@Test.com ", "clave123");

        assertEquals("token", respuesta.getToken());
        assertEquals("Ana", respuesta.getNombre());
        assertEquals("ana@test.com", respuesta.getEmail());
        assertEquals("CLIENTE", respuesta.getRol());
    }

    @Test
    void iniciarSesionConCamposNulosFallaSinConsultarLaBase() {
        assertThrows(CredencialesInvalidasException.class, () -> usuarioService.iniciarSesion(null, "clave123"));
        assertThrows(CredencialesInvalidasException.class, () -> usuarioService.iniciarSesion("ana@test.com", null));

        verifyNoInteractions(usuarioRepository);
    }

    @Test
    void iniciarSesionNoRevelaSiElCorreoExiste() {
        Usuario usuario = usuarioExistente(EstadoUsuario.ACTIVO);
        when(usuarioRepository.findByEmail("ana@test.com")).thenReturn(Optional.of(usuario));
        when(usuarioRepository.findByEmail("nadie@test.com")).thenReturn(Optional.empty());
        when(passwordEncoder.matches("mala", "hash-viejo")).thenReturn(false);

        CredencialesInvalidasException conCorreoExistente = assertThrows(CredencialesInvalidasException.class,
                () -> usuarioService.iniciarSesion("ana@test.com", "mala"));
        CredencialesInvalidasException conCorreoInexistente = assertThrows(CredencialesInvalidasException.class,
                () -> usuarioService.iniciarSesion("nadie@test.com", "mala"));

        assertEquals(conCorreoExistente.getMessage(), conCorreoInexistente.getMessage());
    }

    @Test
    void iniciarSesionConUsuarioInactivoYContraseniaMalaNoRevelaElEstado() {
        Usuario inactivo = usuarioExistente(EstadoUsuario.INACTIVO);
        when(usuarioRepository.findByEmail("ana@test.com")).thenReturn(Optional.of(inactivo));
        when(passwordEncoder.matches("mala", "hash-viejo")).thenReturn(false);

        assertThrows(CredencialesInvalidasException.class, () -> usuarioService.iniciarSesion("ana@test.com", "mala"));
        verifyNoInteractions(jwtUtil);
    }

    @Test
    void iniciarSesionSinRolAsignadoEmiteTokenDeCliente() {
        Usuario sinRol = usuarioExistente(EstadoUsuario.ACTIVO);
        sinRol.setRol(null);
        when(usuarioRepository.findByEmail("ana@test.com")).thenReturn(Optional.of(sinRol));
        when(passwordEncoder.matches("clave123", "hash-viejo")).thenReturn(true);
        when(jwtUtil.generarToken("ana@test.com", 1L, "CLIENTE")).thenReturn("token");

        LoginResponseDTO respuesta = usuarioService.iniciarSesion("ana@test.com", "clave123");

        assertEquals("CLIENTE", respuesta.getRol());
        assertNotEquals("ADMIN", respuesta.getRol());
    }

    @Test
    void cerrarSesionAceptaTokenValido() {
        when(jwtUtil.validarToken("token-bueno")).thenReturn(true);

        assertDoesNotThrow(() -> usuarioService.cerrarSesion("token-bueno"));
    }

    @Test
    void cerrarSesionRechazaTokenNuloVacioOInvalido() {
        when(jwtUtil.validarToken("token-malo")).thenReturn(false);

        assertThrows(IllegalArgumentException.class, () -> usuarioService.cerrarSesion(null));
        assertThrows(IllegalArgumentException.class, () -> usuarioService.cerrarSesion(""));
        assertThrows(IllegalArgumentException.class, () -> usuarioService.cerrarSesion("token-malo"));
    }
}
