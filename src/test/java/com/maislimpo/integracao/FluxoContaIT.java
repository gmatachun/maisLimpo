package com.maislimpo.integracao;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.Map;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;

import com.maislimpo.entity.Usuario;

import jakarta.servlet.http.Cookie;

class FluxoContaIT extends IntegracaoBase {

    @Test
    void cadastroConfirmacaoELogin() throws Exception {
        cadastrar(VOLUNTARIO, SENHA, "voluntario").andExpect(status().isCreated());
        login(VOLUNTARIO, SENHA, false).andExpect(status().isBadRequest());

        String token = ultimoToken();
        postar("/usuario/confirmar-token", token).andExpect(status().isOk());
        postar("/usuario/confirmar-token", token).andExpect(status().isBadRequest());

        login(VOLUNTARIO, "Errada123", false).andExpect(status().isUnauthorized());
        login(VOLUNTARIO, SENHA, false).andExpect(status().isOk());
        Usuario salvo = usuarios.findByEmail(VOLUNTARIO).orElseThrow();
        assertThat(salvo.getSenha()).startsWith("$2a$10$");
        assertThat(salvo.getTipoUsuario()).isEqualTo("VOLUNTARIO");
    }

    @Test
    void tokenDeConfirmacaoExpiradoERecusado() throws Exception {
        cadastrar(VOLUNTARIO, SENHA, "voluntario");
        Usuario pendente = usuarios.findByEmail(VOLUNTARIO).orElseThrow();
        pendente.setDataExpiracaoToken(LocalDateTime.now().minusMinutes(1));
        usuarios.save(pendente);
        postar("/usuario/confirmar-token", ultimoToken()).andExpect(status().isBadRequest());
    }

    @Test
    void emailConfirmadoNaoPodeSerCadastradoDeNovo() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        cadastrar(VOLUNTARIO, SENHA, "ong").andExpect(status().isConflict());
    }

    @Test
    void falhaDeSmtpNaoDeixaCadastroPelaMetade() throws Exception {
        doThrow(new MailSendException("fora do ar")).when(mailSender).send(any(SimpleMailMessage.class));
        cadastrar(VOLUNTARIO, SENHA, "voluntario").andExpect(status().is5xxServerError());
        assertThat(usuarios.count()).isZero();
    }

    @Test
    void lembrarDeMimReconheceOUsuario() throws Exception {
        criarConta(ONG, "ong");
        mvc.perform(get("/usuario/login-com-token").cookie(cookieDe(ONG))).andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(ONG)).andExpect(jsonPath("$.tipoUsuario").value("ONG"));
    }

    @Test
    void redefinicaoDeSenhaCompletaComTokenDeUsoUnico() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        postar("/usuario/esqueci-senha", Map.of("email", VOLUNTARIO)).andExpect(status().isOk());
        String token = ultimoToken();
        Map<String, String> nova = Map.of("novaSenha", "Nova1234");

        postar("/usuario/validar-token-senha", Map.of("token", token)).andExpect(status().isOk());
        postar("/usuario/redefinir-senha?token=" + token, nova).andExpect(status().isOk());
        postar("/usuario/redefinir-senha?token=" + token, nova).andExpect(status().isBadRequest());
        login(VOLUNTARIO, SENHA, false).andExpect(status().isUnauthorized());
        login(VOLUNTARIO, "Nova1234", false).andExpect(status().isOk());
    }

    @Test
    void tokenDeRedefinicaoExpiradoERecusado() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        postar("/usuario/esqueci-senha", Map.of("email", VOLUNTARIO));
        Usuario usuario = usuarios.findByEmail(VOLUNTARIO).orElseThrow();
        usuario.setResetExpiracaoToken(LocalDateTime.now().minusMinutes(1));
        usuarios.save(usuario);
        postar("/usuario/redefinir-senha?token=" + ultimoToken(), Map.of("novaSenha", "Nova1234"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void denunciaEGravadaEListadaParaOng() throws Exception {
        Long autor = criarConta(VOLUNTARIO, "voluntario");
        criarConta(ONG, "ong");
        denunciar(autor, "Gonzaga", "lixo na areia", cookieDe(VOLUNTARIO)).andExpect(status().isOk());

        assertThat(denuncias.findByUsuarioId(autor)).hasSize(1);
        mvc.perform(get("/denuncias").cookie(cookieDe(ONG))).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nomePraia").value("Gonzaga"))
                .andExpect(jsonPath("$[0].emailUsuario").value(VOLUNTARIO));
    }

    @Test
    @Disabled("BUG-6: login sem 'lembrar de mim' nao cria sessao; o hub devolve o usuario para a tela de login")
    void loginSemLembrarDeveManterOUsuarioLogado() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        Cookie[] cookies = login(VOLUNTARIO, SENHA, false).andReturn().getResponse().getCookies();
        assertThat(cookies).isNotEmpty();
        mvc.perform(get("/usuario/login-com-token").cookie(cookies)).andExpect(status().isOk());
    }

    @Test
    @Disabled("BUG-20: o mesmo e-mail com maiusculas cria outra conta")
    void emailNaoDeveDiferenciarMaiusculas() throws Exception {
        criarConta(VOLUNTARIO, "voluntario");
        cadastrar(VOLUNTARIO.toUpperCase(), SENHA, "voluntario").andExpect(status().isConflict());
    }
}
