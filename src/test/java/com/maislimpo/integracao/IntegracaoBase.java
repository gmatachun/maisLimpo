package com.maislimpo.integracao;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.PostgreSQLContainer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.maislimpo.repository.DenunciaRepository;
import com.maislimpo.repository.LembrarTokenRepository;
import com.maislimpo.repository.UsuarioRepository;

import jakarta.servlet.http.Cookie;

/**
 * Sobe a aplicacao inteira com um PostgreSQL 16 descartavel (Testcontainers).
 * O e-mail e sempre simulado: as mensagens ficam na lista {@link #caixaDeEntrada}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegracaoBase {

    protected static final String SENHA = "Senha123";
    protected static final String VOLUNTARIO = "teste+1@example.com";
    protected static final String ONG = "teste+2@example.com";

    // Um unico container para todas as classes; o Testcontainers o remove no fim
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");
    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registro.add("spring.datasource.username", POSTGRES::getUsername);
        registro.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected UsuarioRepository usuarios;
    @Autowired
    protected DenunciaRepository denuncias;
    @Autowired
    protected LembrarTokenRepository lembrarTokens;
    @MockitoBean
    protected JavaMailSender mailSender;

    protected final List<SimpleMailMessage> caixaDeEntrada = new ArrayList<>();
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void prepararAmbiente() {
        lembrarTokens.deleteAll();
        denuncias.deleteAll();
        usuarios.deleteAll();
        doAnswer(chamada -> caixaDeEntrada.add(chamada.getArgument(0)))
                .when(mailSender).send(any(SimpleMailMessage.class));
    }

    protected ResultActions postar(String rota, Object corpo, Cookie... cookies) throws Exception {
        var requisicao = post(rota).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(corpo));
        return mvc.perform(cookies.length == 0 ? requisicao : requisicao.cookie(cookies));
    }

    protected ResultActions cadastrar(String email, String senha, String tipo) throws Exception {
        return postar("/usuario/cadastro", Map.of("email", email, "senha", senha, "tipoUsuario", tipo));
    }

    protected String ultimoToken() {
        Matcher token = Pattern.compile("Token[^:\\n]*: (\\S+)")
                .matcher(caixaDeEntrada.get(caixaDeEntrada.size() - 1).getText());
        if (!token.find()) {
            throw new AssertionError("E-mail sem token");
        }
        return token.group(1);
    }

    protected Long criarConta(String email, String tipo) throws Exception {
        cadastrar(email, SENHA, tipo);
        postar("/usuario/confirmar-token", ultimoToken());
        return usuarios.findByEmail(email).orElseThrow().getId();
    }

    protected ResultActions login(String email, String senha, boolean lembrar) throws Exception {
        return postar("/usuario/login", Map.of("email", email, "senha", senha, "lembrar", lembrar));
    }

    protected Cookie cookieDe(String email) throws Exception {
        return login(email, SENHA, true).andReturn().getResponse().getCookie("lembrar-me-token");
    }

    protected ResultActions denunciar(Long usuarioId, String praia, String texto, Cookie cookie) throws Exception {
        return postar("/denuncias", Map.of("usuarioId", usuarioId, "nomePraia", praia, "textoDenuncia", texto), cookie);
    }
}
