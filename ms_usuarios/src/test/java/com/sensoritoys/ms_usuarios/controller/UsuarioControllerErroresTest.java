package com.sensoritoys.ms_usuarios.controller;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.sensoritoys.ms_usuarios.exception.CredencialesInvalidasException;
import com.sensoritoys.ms_usuarios.exception.EmailYaRegistradoException;
import com.sensoritoys.ms_usuarios.exception.GlobalExceptionHandler;
import com.sensoritoys.ms_usuarios.exception.UsuarioInactivoException;
import com.sensoritoys.ms_usuarios.model.EstadoUsuario;
import com.sensoritoys.ms_usuarios.model.NombreRol;
import com.sensoritoys.ms_usuarios.model.Rol;
import com.sensoritoys.ms_usuarios.model.Usuario;
import com.sensoritoys.ms_usuarios.service.UsuarioService;

import jakarta.persistence.EntityNotFoundException;

@ExtendWith(MockitoExtension.class)
class UsuarioControllerErroresTest {

    @Mock
    private UsuarioService usuarioService;

    @InjectMocks
    private UsuarioController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void preparar() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private static final String LOGIN = "{\"email\":\"ana@test.com\",\"contrasenia\":\"clave123\"}";

    @Test
    void loginConCredencialesInvalidasDevuelve401ConMensaje() throws Exception {
        when(usuarioService.iniciarSesion(anyString(), anyString())).thenThrow(new CredencialesInvalidasException());

        mockMvc.perform(post("/api/v1/usuarios/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Credenciales inválidas"));
    }

    @Test
    void loginDeUsuarioInactivoDevuelve403() throws Exception {
        when(usuarioService.iniciarSesion(anyString(), anyString())).thenThrow(new UsuarioInactivoException());

        mockMvc.perform(post("/api/v1/usuarios/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void registroConCorreoRepetidoDevuelve409() throws Exception {
        when(usuarioService.registrarUsuario(any())).thenThrow(new EmailYaRegistradoException("correo repetido"));

        mockMvc.perform(post("/api/v1/usuarios/registro").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana\",\"email\":\"ana@test.com\",\"contrasenia\":\"clave123\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("correo repetido"));
    }

    @Test
    void registroConDatosInvalidosDevuelve400ConElMotivo() throws Exception {
        when(usuarioService.registrarUsuario(any())).thenThrow(new IllegalArgumentException("El nombre es obligatorio"));

        mockMvc.perform(post("/api/v1/usuarios/registro").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("El nombre es obligatorio"));
    }

    @Test
    void actualizarUsuarioInexistenteDevuelve404() throws Exception {
        when(usuarioService.actualizarUsuario(anyLong(), any()))
                .thenThrow(new EntityNotFoundException("No existe el usuario con ID: 9"));

        mockMvc.perform(put("/api/v1/usuarios/9").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Ana\",\"email\":\"ana@test.com\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("No existe el usuario con ID: 9"));
    }

    @Test
    void obtenerUsuarioInexistenteDevuelve404() throws Exception {
        when(usuarioService.obtenerUsuarioPorId(9L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/v1/usuarios/9")).andExpect(status().isNotFound());
    }

    @Test
    void obtenerUsuarioNoExponeLaContrasenia() throws Exception {
        Usuario usuario = new Usuario(1L, "Ana", "ana@test.com", "hash-secreto", null, null,
                EstadoUsuario.ACTIVO, null, new Rol(2L, NombreRol.CLIENTE));
        when(usuarioService.obtenerUsuarioPorId(1L)).thenReturn(Optional.of(usuario));

        mockMvc.perform(get("/api/v1/usuarios/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ana@test.com"))
                .andExpect(jsonPath("$.rol").value("CLIENTE"))
                .andExpect(jsonPath("$.contraseniaHash").doesNotExist())
                .andExpect(jsonPath("$.contrasenia").doesNotExist());
    }

    @Test
    void cambiarContraseniaIncorrectaDevuelve400() throws Exception {
        doThrow(new IllegalArgumentException("La contraseña actual no es correcta"))
                .when(usuarioService).cambiarContrasenia(anyLong(), anyString(), anyString());

        mockMvc.perform(patch("/api/v1/usuarios/1/contrasenia").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contraseniaActual\":\"mala\",\"contraseniaNueva\":\"nueva1234\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("La contraseña actual no es correcta"));
    }

    @Test
    void cambiarContraseniaExitosoDevuelve204YPasaLosDatosAlServicio() throws Exception {
        mockMvc.perform(patch("/api/v1/usuarios/1/contrasenia").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contraseniaActual\":\"actual123\",\"contraseniaNueva\":\"nueva1234\"}"))
                .andExpect(status().isNoContent());

        verify(usuarioService).cambiarContrasenia(1L, "actual123", "nueva1234");
    }

    @Test
    void activarUsuarioDevuelve204() throws Exception {
        mockMvc.perform(put("/api/v1/usuarios/1/activar")).andExpect(status().isNoContent());

        verify(usuarioService).activarUsuario(1L);
    }
}
