package com.sensoritoys.ms_usuarios.config;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

class JwtUtilTest {

    private static final String SECRET = "sensoritoys-clave-secreta-muy-segura-para-jwt-2026-xyz";
    private static final String OTRA_CLAVE = "otra-clave-completamente-distinta-de-mas-de-32-caracteres";

    private final JwtUtil jwtUtil = new JwtUtil(SECRET);

    private Claims leer(String token) {
        return Jwts.parser()
                .verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    @Test
    void tokenGeneradoLlevaCorreoIdYRolQueElGatewayNecesita() {
        Claims claims = leer(jwtUtil.generarToken("ana@test.com", 7L, "ADMIN"));

        assertEquals("ana@test.com", claims.getSubject());
        assertEquals("7", claims.get("uid", String.class));
        assertEquals("ADMIN", claims.get("rol", String.class));
    }

    @Test
    void tokenExpiraEnDiezHoras() {
        Claims claims = leer(jwtUtil.generarToken("ana@test.com", 7L, "CLIENTE"));

        long duracion = claims.getExpiration().getTime() - claims.getIssuedAt().getTime();

        assertEquals(10L * 60 * 60 * 1000, duracion, 2000);
    }

    @Test
    void tokenPropioEsValidoYPermiteExtraerElCorreo() {
        String token = jwtUtil.generarToken("ana@test.com", 7L, "CLIENTE");

        assertTrue(jwtUtil.validarToken(token));
        assertEquals("ana@test.com", jwtUtil.extraerEmail(token));
    }

    @Test
    void tokenFirmadoConOtraClaveNoEsValido() {
        String token = new JwtUtil(OTRA_CLAVE).generarToken("ana@test.com", 7L, "ADMIN");

        assertFalse(jwtUtil.validarToken(token));
    }

    @Test
    void tokenAlteradoNoEsValido() {
        String token = jwtUtil.generarToken("ana@test.com", 7L, "CLIENTE");
        String[] partes = token.split("\\.");
        String payloadFalso = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"ana@test.com\",\"uid\":\"7\",\"rol\":\"ADMIN\"}".getBytes(StandardCharsets.UTF_8));

        assertFalse(jwtUtil.validarToken(partes[0] + "." + payloadFalso + "." + partes[2]));
    }

    @Test
    void tokenExpiradoNoEsValido() {
        String vencido = Jwts.builder()
                .subject("ana@test.com")
                .expiration(new Date(System.currentTimeMillis() - 1000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertFalse(jwtUtil.validarToken(vencido));
    }

    @Test
    void textoQueNoEsUnTokenNoEsValido() {
        assertFalse(jwtUtil.validarToken("esto-no-es-un-jwt"));
        assertFalse(jwtUtil.validarToken(""));
    }
}
