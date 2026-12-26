package com.maislimpo.controller;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.maislimpo.entity.Usuario;
import com.maislimpo.exception.EmailNaoConfirmadoException;
import com.maislimpo.exception.SenhaInvalidaException;
import com.maislimpo.exception.TokenExpiradoException;
import com.maislimpo.exception.TokenInvalidoException;
import com.maislimpo.exception.UsuarioNaoEncontradoException;
import com.maislimpo.service.UsuarioService;

import jakarta.servlet.http.Cookie;

@WebMvcTest(UsuarioController.class)
@ActiveProfiles("test")
class UsuarioControllerTest {

    private static final String LOGIN = """
            {"email":"a@example.com","senha":"Senha123","lembrar":%s}""";
    private static final String CADASTRO = """
            {"email":"a@example.com","senha":"Senha123","tipoUsuario":"ong"}""";

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private UsuarioService service;

    private ResultActions postar(String rota, String json) throws Exception {
        return mvc.perform(post("/usuario/" + rota).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private static Usuario usuario() {
        Usuario usuario = new Usuario();
        usuario.setId(1L);
        usuario.setEmail("a@example.com");
        usuario.setTipoUsuario("ONG");
        return usuario;
    }

    @Test
    void loginComLembrarCriaCookieHttpOnly() throws Exception {
        when(service.verificarCredenciais("a@example.com", "Senha123")).thenReturn(usuario());
        when(service.gerarTokenLembrarMe(any())).thenReturn("tok");
        postar("login", LOGIN.formatted(true)).andExpect(status().isOk())
                .andExpect(cookie().value("lembrar-me-token", "tok"))
                .andExpect(cookie().httpOnly("lembrar-me-token", true));
    }

    @Test
    void errosDeLoginPassamPeloHandlerEmJson() throws Exception {
        when(service.verificarCredenciais(anyString(), anyString()))
                .thenThrow(new SenhaInvalidaException("Senha incorreta."))
                .thenThrow(new UsuarioNaoEncontradoException("nao existe"))
                .thenThrow(new EmailNaoConfirmadoException("confirme"));
        postar("login", LOGIN.formatted(false)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.erro").value("Senha incorreta."));
        postar("login", LOGIN.formatted(false)).andExpect(jsonPath("$.erro").value("nao existe"));
        postar("login", LOGIN.formatted(false)).andExpect(status().isBadRequest());
    }

    @Test
    @Disabled("BUG-13: login de conta nao confirmada responde sem o campo 'erro'; a tela mostra a data/hora no lugar")
    void loginNaoConfirmadoDeveExplicarOMotivoEmJson() throws Exception {
        when(service.verificarCredenciais(anyString(), anyString()))
                .thenThrow(new EmailNaoConfirmadoException("confirme"));
        postar("login", LOGIN.formatted(false)).andExpect(jsonPath("$.erro").value("confirme"));
    }

    @Test
    void cadastroValidoRetorna201() throws Exception {
        postar("cadastro", CADASTRO).andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"email\":\"a@example.com\",\"senha\":\"abc\",\"tipoUsuario\":\"ong\"}",
            "{\"email\":\"a@example.com\",\"senha\":\"semmaiuscula1\",\"tipoUsuario\":\"ong\"}",
            "{\"email\":\"invalido\",\"senha\":\"Senha123\",\"tipoUsuario\":\"ong\"}",
            "{}" })
    void cadastroInvalidoRetorna400SemChamarOService(String json) throws Exception {
        postar("cadastro", json).andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
        verify(service, never()).registrarNovoUsuario(any());
    }

    @Test
    void cadastroDuplicadoRetorna409() throws Exception {
        when(service.registrarNovoUsuario(any())).thenThrow(new IllegalArgumentException("ja existe"));
        postar("cadastro", CADASTRO).andExpect(status().isConflict());
    }

    @Test
    void erroInesperadoNoCadastroRetorna500SemDetalhes() throws Exception {
        when(service.registrarNovoUsuario(any())).thenThrow(new IllegalStateException("detalhe interno"));
        postar("cadastro", CADASTRO).andExpect(status().isInternalServerError())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString("detalhe interno"))));
    }

    @Test
    @Disabled("BUG-11: erros 409 e 500 do cadastro saem em texto simples; o front espera JSON")
    void errosDoCadastroDevemSerJson() throws Exception {
        when(service.registrarNovoUsuario(any())).thenThrow(new IllegalArgumentException("ja existe"))
                .thenThrow(new IllegalStateException("x"));
        postar("cadastro", CADASTRO).andExpect(jsonPath("$.erro").value("ja existe"));
        postar("cadastro", CADASTRO).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.erro").exists());
    }

    @Test
    @Disabled("BUG-12: cadastro sem tipoUsuario causa NullPointerException e erro 500")
    void cadastroSemTipoDeveRetornar400() throws Exception {
        postar("cadastro", "{\"email\":\"a@example.com\",\"senha\":\"Senha123\"}").andExpect(status().isBadRequest());
    }

    @Test
    @Disabled("BUG-12: cadastro aceita qualquer tipoUsuario, como ADMIN")
    void cadastroComTipoInventadoDeveRetornar400() throws Exception {
        postar("cadastro", CADASTRO.replace("ong", "ADMIN")).andExpect(status().isBadRequest());
    }

    @Test
    void confirmarToken() throws Exception {
        postar("confirmar-token", "\"t1\"").andExpect(status().isOk());
        verify(service).confirmarEmail("t1");
        doThrow(new TokenExpiradoException("expirou")).when(service).confirmarEmail("t2");
        doThrow(new TokenInvalidoException("invalido")).when(service).confirmarEmail("t3");
        postar("confirmar-token", "\"t2\"").andExpect(status().isBadRequest()).andExpect(content().string("expirou"));
        postar("confirmar-token", "\"t3\"").andExpect(status().isBadRequest());
    }

    @Test
    void esqueciSenhaRespondeIgualMesmoComErroInterno() throws Exception {
        String normal = postar("esqueci-senha", "{\"email\":\"a@example.com\"}").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        doThrow(new RuntimeException("smtp")).when(service).processarPedidoRedefinicao(anyString());
        postar("esqueci-senha", "{\"email\":\"b@example.com\"}").andExpect(status().isOk())
                .andExpect(content().string(normal));
    }

    @Test
    void redefinirSenha() throws Exception {
        postar("redefinir-senha?token=t", "{\"novaSenha\":\"Nova1234\"}").andExpect(status().isOk());
        postar("redefinir-senha?token=t", "{\"novaSenha\":\"abc\"}").andExpect(status().isBadRequest());
        postar("redefinir-senha?token=t", "{}").andExpect(status().isBadRequest());
        doThrow(new RuntimeException("expirado")).when(service).redefinirSenhaComToken("v", "Nova1234");
        postar("redefinir-senha?token=v", "{\"novaSenha\":\"Nova1234\"}").andExpect(status().isBadRequest());
    }

    @Test
    @Disabled("BUG-8: redefinicao aceita senha fraca (so verifica o tamanho), diferente do cadastro")
    void redefinirDeveExigirAMesmaPoliticaDoCadastro() throws Exception {
        postar("redefinir-senha?token=t", "{\"novaSenha\":\"aaaaaa\"}").andExpect(status().isBadRequest());
    }

    @Test
    void validarTokenDeSenha() throws Exception {
        postar("validar-token-senha", "{\"token\":\"t\"}").andExpect(status().isOk());
        doThrow(new TokenInvalidoException("invalido")).when(service).validarTokenSenha("x");
        postar("validar-token-senha", "{\"token\":\"x\"}").andExpect(status().isBadRequest());
    }

    @Test
    void loginComCookie() throws Exception {
        when(service.loginComTokenLembrarMe("ok")).thenReturn(usuario());
        mvc.perform(get("/usuario/login-com-token").cookie(new Cookie("lembrar-me-token", "ok")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tipoUsuario").value("ONG"))
                .andExpect(jsonPath("$.senha").isEmpty());
        mvc.perform(get("/usuario/login-com-token").cookie(new Cookie("lembrar-me-token", "nao")))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/usuario/login-com-token")).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutApagaCookieERedireciona() throws Exception {
        mvc.perform(get("/usuario/logout")).andExpect(redirectedUrl("/index.html"))
                .andExpect(cookie().maxAge("lembrar-me-token", 0));
    }
}
