package com.maislimpo.seguranca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;

import com.maislimpo.integracao.IntegracaoBase;

import jakarta.servlet.http.Cookie;

class SegurancaIT extends IntegracaoBase {

    // ---------- Protecoes que ja funcionam ----------

    @Test
    void sqlInjectionETratadoComoTexto() throws Exception {
        Long id = criarConta(VOLUNTARIO, "voluntario");
        String ataque = "'); DROP TABLE denuncias;--";
        login("' OR '1'='1", SENHA, false).andExpect(status().is4xxClientError());
        denunciar(id, "Gonzaga", ataque, cookieDe(VOLUNTARIO)).andExpect(status().isOk());
        assertThat(denuncias.findAll()).singleElement()
                .satisfies(d -> assertThat(d.getTextoDenuncia()).isEqualTo(ataque));
    }

    @Test
    void apiDevolveTextoComHtmlSomenteComoJson() throws Exception {
        Long id = criarConta(VOLUNTARIO, "voluntario");
        criarConta(ONG, "ong");
        denunciar(id, "Gonzaga", "<img src=x onerror=alert(1)>", cookieDe(VOLUNTARIO)).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("<img"))));
        mvc.perform(get("/denuncias").cookie(cookieDe(ONG)))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    @Test
    void esqueciSenhaNaoRevelaSeOEmailExiste() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        MockHttpServletResponse existe = postar("/usuario/esqueci-senha", Map.of("email", VOLUNTARIO)).andReturn().getResponse();
        MockHttpServletResponse naoExiste = postar("/usuario/esqueci-senha", Map.of("email", "x@example.com")).andReturn().getResponse();
        assertThat(naoExiste.getStatus()).isEqualTo(existe.getStatus());
        assertThat(naoExiste.getContentAsString()).isEqualTo(existe.getContentAsString());
    }

    @Test
    void cookieDeLembrarEHttpOnlyETokenEAleatorio() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        Cookie primeiro = cookieDe(VOLUNTARIO);
        assertThat(primeiro.isHttpOnly()).isTrue();
        assertThat(cookieDe(VOLUNTARIO).getValue()).isNotEqualTo(primeiro.getValue());
    }

    @Test
    void corsRecusaOrigemDesconhecidaEActuatorNaoEstaExposto() throws Exception {
        mvc.perform(get("/denuncias").header(HttpHeaders.ORIGIN, "https://evil.example")).andExpect(status().isForbidden());
        mvc.perform(get("/actuator")).andExpect(status().isNotFound());
    }

    @Test
    void jsonInvalidoNaoExpoeDetalhes() throws Exception {
        mvc.perform(post("/usuario/login").contentType(MediaType.APPLICATION_JSON).content("{x"))
                .andExpect(status().isBadRequest()).andExpect(content().string(not(containsString("Exception"))));
    }

    // ---------- Falhas comprovadas (habilite o teste depois de corrigir) ----------

    @Test
    @Disabled("BUG-1: o login devolve a entidade Usuario inteira, com o hash da senha")
    void loginNaoDeveDevolverHashDaSenha() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        login(VOLUNTARIO, SENHA, true).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("$2a$"))))
                .andExpect(jsonPath("$.resetSenhaToken").doesNotExist());
    }

    @Test
    @Disabled("BUG-2: GET /denuncias nao exige login")
    void listarSemLoginDeveSerRecusado() throws Exception {
        int codigo = mvc.perform(get("/denuncias")).andReturn().getResponse().getStatus();
        assertThat(codigo).isIn(401, 403);
    }

    @Test
    @Disabled("BUG-2: GET /denuncias nao confere o perfil; Voluntario ve o painel da ONG")
    void listarComoVoluntarioDeveSerRecusado() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        mvc.perform(get("/denuncias").cookie(cookieDe(VOLUNTARIO))).andExpect(status().isForbidden());
    }

    @Test
    @Disabled("BUG-3: POST /denuncias aceita qualquer pessoa sem login")
    void denunciarSemLoginDeveSerRecusado() throws Exception {
        Long id = criarConta(VOLUNTARIO, "voluntario");
        int codigo = postar("/denuncias", Map.of("usuarioId", id, "nomePraia", "Gonzaga", "textoDenuncia", "x"))
                .andReturn().getResponse().getStatus();
        assertThat(codigo).isIn(401, 403);
    }

    @Test
    @Disabled("BUG-3: POST /denuncias confia no usuarioId enviado; da para denunciar em nome de outra pessoa (IDOR)")
    void autorDaDenunciaDeveSerQuemEstaLogado() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        Long outraPessoa = criarConta(ONG, "ong");
        denunciar(outraPessoa, "Gonzaga", "x", cookieDe(VOLUNTARIO));
        assertThat(denuncias.findByUsuarioId(outraPessoa)).isEmpty();
    }

    @Test
    @Disabled("BUG-5: recadastro de e-mail pendente mantem a senha de quem cadastrou primeiro")
    void senhaAtivaDeveSerADoUltimoCadastroConfirmado() throws Exception {
        cadastrar(VOLUNTARIO, "Atacante1", "voluntario");
        cadastrar(VOLUNTARIO, "DonoReal1", "voluntario");
        postar("/usuario/confirmar-token", ultimoToken());
        login(VOLUNTARIO, "Atacante1", false).andExpect(status().is4xxClientError());
        login(VOLUNTARIO, "DonoReal1", false).andExpect(status().isOk());
    }

    @Test
    @Disabled("BUG-7: logout so apaga o cookie do navegador; o token continua valido no servidor")
    void logoutDeveInvalidarOTokenNoServidor() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        Cookie cookie = cookieDe(VOLUNTARIO);
        mvc.perform(get("/usuario/logout").cookie(cookie));
        mvc.perform(get("/usuario/login-com-token").cookie(cookie)).andExpect(status().isUnauthorized());
    }

    @Test
    @Disabled("BUG-7: trocar a senha nao derruba os acessos 'lembrar de mim' antigos")
    void trocaDeSenhaDeveInvalidarTokensAntigos() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        Cookie cookie = cookieDe(VOLUNTARIO);
        postar("/usuario/esqueci-senha", Map.of("email", VOLUNTARIO));
        postar("/usuario/redefinir-senha?token=" + ultimoToken(), Map.of("novaSenha", "Nova1234")).andExpect(status().isOk());
        mvc.perform(get("/usuario/login-com-token").cookie(cookie)).andExpect(status().isUnauthorized());
    }

    @Test
    @Disabled("BUG-9: o login revela se o e-mail tem cadastro (404 x 401)")
    void loginDeveResponderIgualParaEmailInexistente() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        MockHttpServletResponse existe = login(VOLUNTARIO, "Errada123", false).andReturn().getResponse();
        MockHttpServletResponse naoExiste = login("x@example.com", "Errada123", false).andReturn().getResponse();
        assertThat(naoExiste.getStatus()).isEqualTo(existe.getStatus());
        assertThat(naoExiste.getContentAsString()).isEqualTo(existe.getContentAsString());
    }

    @Test
    @Disabled("BUG-10: nao ha limite de tentativas de login")
    void muitasSenhasErradasDevemSerBloqueadas() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        for (int i = 0; i < 20; i++) {
            login(VOLUNTARIO, "Errada123", false);
        }
        login(VOLUNTARIO, "Errada123", false).andExpect(status().isTooManyRequests());
    }

    @Test
    @Disabled("BUG-15: nome de praia longo devolve o SQL interno na resposta")
    void erroDeBancoNaoDeveAparecerNaResposta() throws Exception {
        Long id = criarConta(VOLUNTARIO, "voluntario");
        denunciar(id, "x".repeat(101), "lixo", cookieDe(VOLUNTARIO)).andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString("insert into"))));
    }

    @Test
    @Disabled("BUG-15: validar-token-senha sem token devolve mensagem interna do JPA")
    void tokenAusenteNaoDeveExporErroInterno() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        criarConta(ONG, "ong");
        postar("/usuario/validar-token-senha", Map.of()).andExpect(status().isBadRequest())
                .andExpect(content().string(not(containsString("unique result"))));
    }

    @Test
    @Disabled("BUG-16: token 'lembrar de mim' e guardado em texto puro no banco")
    void tokenDeveSerGuardadoComHash() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        String valor = cookieDe(VOLUNTARIO).getValue();
        assertThat(lembrarTokens.findAll()).isNotEmpty().noneMatch(t -> t.getToken().equals(valor));
    }

    @Test
    @Disabled("BUG-17: cookie sem SameSite e com validade (60 dias) maior que a do token (30 dias)")
    void cookieDeveTerSameSiteEValidadeCoerente() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        Cookie cookie = cookieDe(VOLUNTARIO);
        assertThat(cookie.getAttribute("SameSite")).isIn("Lax", "Strict");
        assertThat(cookie.getMaxAge()).isLessThanOrEqualTo(30 * 24 * 60 * 60);
    }

    @Test
    @Disabled("BUG-18: respostas sem cabecalhos de seguranca")
    void respostasDevemTerCabecalhosDeSeguranca() throws Exception {
        mvc.perform(get("/index.html")).andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().exists("X-Frame-Options"))
                .andExpect(header().exists("Content-Security-Policy"));
    }
}
