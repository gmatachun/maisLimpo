package com.maislimpo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mindrot.jbcrypt.BCrypt;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.maislimpo.entity.LembrarToken;
import com.maislimpo.entity.Usuario;
import com.maislimpo.exception.EmailNaoConfirmadoException;
import com.maislimpo.exception.SenhaInvalidaException;
import com.maislimpo.exception.TokenExpiradoException;
import com.maislimpo.exception.TokenInvalidoException;
import com.maislimpo.exception.UsuarioNaoEncontradoException;
import com.maislimpo.repository.LembrarTokenRepository;
import com.maislimpo.repository.UsuarioRepository;

@ExtendWith(MockitoExtension.class)
class UsuarioServiceTest {

    private static final String EMAIL = "a@example.com";
    private static final String SENHA = "Senha123";

    @Mock
    private UsuarioRepository usuarios;
    @Mock
    private EmailService emails;
    @Mock
    private LembrarTokenRepository lembrarTokens;
    @InjectMocks
    private UsuarioService service;

    @BeforeEach
    void saveDevolveOProprioObjeto() {
        lenient().when(usuarios.save(any())).thenAnswer(chamada -> chamada.getArgument(0));
    }

    private static Usuario usuario(boolean confirmado) {
        Usuario usuario = new Usuario();
        usuario.setId(1L);
        usuario.setEmail(EMAIL);
        usuario.setSenha(BCrypt.hashpw(SENHA, BCrypt.gensalt(4)));
        usuario.setEmailConfirmado(confirmado);
        return usuario;
    }

    @Test
    void cadastroNovoGuardaHashEEnviaToken() {
        Usuario novo = new Usuario();
        novo.setEmail(EMAIL);
        novo.setSenha(SENHA);

        Usuario salvo = service.registrarNovoUsuario(novo);

        assertThat(salvo.getSenha()).startsWith("$2a$10$");
        assertThat(BCrypt.checkpw(SENHA, salvo.getSenha())).isTrue();
        assertThat(salvo.isEmailConfirmado()).isFalse();
        assertThat(salvo.getDataExpiracaoToken())
                .isCloseTo(LocalDateTime.now().plusHours(24), within(1, ChronoUnit.MINUTES));
        verify(emails).enviarEmailConfirmacaoCadastro(EMAIL, EMAIL, salvo.getTokenConfirmacao());
    }

    @Test
    void cadastroDeEmailConfirmadoERecusado() {
        when(usuarios.findByEmail(EMAIL)).thenReturn(Optional.of(usuario(true)));
        assertThatThrownBy(() -> service.registrarNovoUsuario(usuario(false)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(emails);
    }

    @Test
    void cadastroDeEmailPendenteGeraOutroToken() {
        Usuario pendente = usuario(false);
        pendente.setTokenConfirmacao("antigo");
        when(usuarios.findByEmail(EMAIL)).thenReturn(Optional.of(pendente));

        assertThat(service.registrarNovoUsuario(usuario(false)).getTokenConfirmacao()).isNotEqualTo("antigo");
        verify(emails).enviarEmailConfirmacaoCadastro(eq(EMAIL), eq(EMAIL), anyString());
    }

    @Test
    void confirmarEmailAtivaContaEConsomeToken() {
        Usuario pendente = usuario(false);
        pendente.setTokenConfirmacao("t");
        pendente.setDataExpiracaoToken(LocalDateTime.now().plusMinutes(1));
        when(usuarios.findByTokenConfirmacao("t")).thenReturn(Optional.of(pendente));

        service.confirmarEmail("t");

        assertThat(pendente.isEmailConfirmado()).isTrue();
        assertThat(pendente.getTokenConfirmacao()).isNull();
    }

    @Test
    void confirmarEmailRecusaTokenInvalidoOuExpirado() {
        Usuario pendente = usuario(false);
        pendente.setDataExpiracaoToken(LocalDateTime.now().minusSeconds(1));
        when(usuarios.findByTokenConfirmacao("velho")).thenReturn(Optional.of(pendente));

        assertThatThrownBy(() -> service.confirmarEmail("velho")).isInstanceOf(TokenExpiradoException.class);
        assertThatThrownBy(() -> service.confirmarEmail("nada")).isInstanceOf(TokenInvalidoException.class);
        assertThat(pendente.isEmailConfirmado()).isFalse();
    }

    @Test
    void credenciais() {
        when(usuarios.findByEmail(EMAIL)).thenReturn(Optional.of(usuario(true)));
        assertThat(service.verificarCredenciais(EMAIL, SENHA).getEmail()).isEqualTo(EMAIL);
        assertThatThrownBy(() -> service.verificarCredenciais(EMAIL, "Errada123"))
                .isInstanceOf(SenhaInvalidaException.class);
        assertThatThrownBy(() -> service.verificarCredenciais("x@example.com", SENHA))
                .isInstanceOf(UsuarioNaoEncontradoException.class);
    }

    @Test
    void credenciaisDeContaNaoConfirmadaSaoRecusadas() {
        when(usuarios.findByEmail(EMAIL)).thenReturn(Optional.of(usuario(false)));
        assertThatThrownBy(() -> service.verificarCredenciais(EMAIL, SENHA))
                .isInstanceOf(EmailNaoConfirmadoException.class);
    }

    @Test
    void buscarEDeletarPorId() {
        Usuario existente = usuario(true);
        when(usuarios.findById(1L)).thenReturn(Optional.of(existente));
        when(usuarios.existsById(1L)).thenReturn(true);

        assertThat(service.buscarUsuarioPorId(1L)).isSameAs(existente);
        assertThatThrownBy(() -> service.buscarUsuarioPorId(2L)).isInstanceOf(IllegalArgumentException.class);
        service.deletarUsuario(1L);
        verify(usuarios).deleteById(1L);
        assertThatThrownBy(() -> service.deletarUsuario(2L)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void pedidoDeRedefinicaoCriaTokenDeUmaHora() {
        Usuario existente = usuario(true);
        when(usuarios.findByEmail(EMAIL)).thenReturn(Optional.of(existente));

        service.processarPedidoRedefinicao(EMAIL);

        assertThat(existente.getResetExpiracaoToken())
                .isCloseTo(LocalDateTime.now().plusHours(1), within(1, ChronoUnit.MINUTES));
        verify(emails).enviarEmailRedefinicaoSenha(EMAIL, existente.getResetSenhaToken());
    }

    @Test
    void pedidoParaEmailInexistenteNaoEnviaNada() {
        service.processarPedidoRedefinicao("x@example.com");
        verifyNoInteractions(emails);
        verify(usuarios, never()).save(any());
    }

    @Test
    void redefinirTrocaSenhaEConsomeToken() {
        Usuario existente = usuario(true);
        existente.setResetSenhaToken("r");
        existente.setResetExpiracaoToken(LocalDateTime.now().plusMinutes(1));
        when(usuarios.findByResetSenhaToken("r")).thenReturn(Optional.of(existente));

        service.validarTokenSenha("r");
        service.redefinirSenhaComToken("r", "Nova1234");

        assertThat(BCrypt.checkpw("Nova1234", existente.getSenha())).isTrue();
        assertThat(existente.getResetSenhaToken()).isNull();
    }

    @Test
    void redefinirRecusaTokenInvalidoOuExpirado() {
        Usuario existente = usuario(true);
        String hashAntigo = existente.getSenha();
        existente.setResetExpiracaoToken(LocalDateTime.now().minusSeconds(1));
        when(usuarios.findByResetSenhaToken("velho")).thenReturn(Optional.of(existente));

        assertThatThrownBy(() -> service.redefinirSenhaComToken("velho", "Nova1234"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("expirado");
        assertThatThrownBy(() -> service.redefinirSenhaComToken("nada", "Nova1234"))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("inválido");
        assertThatThrownBy(() -> service.validarTokenSenha("velho")).isInstanceOf(TokenExpiradoException.class);
        assertThatThrownBy(() -> service.validarTokenSenha("nada")).isInstanceOf(TokenInvalidoException.class);
        assertThat(existente.getSenha()).isEqualTo(hashAntigo);
    }

    @Test
    void tokenLembrarMeValeTrintaDias() {
        Usuario existente = usuario(true);
        String valor = service.gerarTokenLembrarMe(existente);

        ArgumentCaptor<LembrarToken> captor = ArgumentCaptor.forClass(LembrarToken.class);
        verify(lembrarTokens).save(captor.capture());
        assertThat(valor).isNotBlank().isNotEqualTo(service.gerarTokenLembrarMe(existente));
        assertThat(captor.getValue().getUsuario()).isSameAs(existente);
        assertThat(captor.getValue().getDataExpiracao())
                .isCloseTo(LocalDateTime.now().plusDays(30), within(1, ChronoUnit.MINUTES));
    }

    @Test
    void loginComTokenAceitaValidoEApagaExpirado() {
        Usuario existente = usuario(true);
        LembrarToken valido = new LembrarToken(1L, "ok", existente, LocalDateTime.now().plusDays(1));
        LembrarToken expirado = new LembrarToken(2L, "velho", existente, LocalDateTime.now().minusDays(1));
        when(lembrarTokens.findByToken("ok")).thenReturn(Optional.of(valido));
        when(lembrarTokens.findByToken("velho")).thenReturn(Optional.of(expirado));

        assertThat(service.loginComTokenLembrarMe("ok")).isSameAs(existente);
        assertThat(service.loginComTokenLembrarMe("velho")).isNull();
        assertThat(service.loginComTokenLembrarMe("nada")).isNull();
        verify(lembrarTokens).delete(expirado);
    }
}
