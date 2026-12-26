package com.maislimpo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import com.maislimpo.exception.EmailNaoConfirmadoException;

@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    private static final String REMETENTE = "naoresponda@example.com";

    @Mock
    private JavaMailSender mailSender;
    private EmailService service;

    @BeforeEach
    void criar() {
        service = new EmailService(mailSender);
        ReflectionTestUtils.setField(service, "fromEmail", REMETENTE);
    }

    private SimpleMailMessage enviada() {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());
        return captor.getValue();
    }

    @Test
    void confirmacaoLevaTokenAoDestinatario() {
        service.enviarEmailConfirmacaoCadastro("a@example.com", "Ana", "tok-1");
        SimpleMailMessage mensagem = enviada();
        assertThat(mensagem.getTo()).containsExactly("a@example.com");
        assertThat(mensagem.getText()).contains("Ana", "tok-1");
    }

    @Test
    void redefinicaoLevaTokenERemetente() {
        service.enviarEmailRedefinicaoSenha("a@example.com", "tok-2");
        SimpleMailMessage mensagem = enviada();
        assertThat(mensagem.getFrom()).isEqualTo(REMETENTE);
        assertThat(mensagem.getText()).contains("tok-2");
    }

    @Test
    void argumentoInvalidoNaConfirmacaoViraExcecaoDoProjeto() {
        doThrow(new IllegalArgumentException("x")).when(mailSender).send(any(SimpleMailMessage.class));
        assertThatThrownBy(() -> service.enviarEmailConfirmacaoCadastro("a@example.com", "Ana", "t"))
                .isInstanceOf(EmailNaoConfirmadoException.class);
    }

    @Test
    void falhaDeSmtpNaRedefinicaoViraErroSemDetalheInterno() {
        doThrow(new MailSendException("smtp interno")).when(mailSender).send(any(SimpleMailMessage.class));
        assertThatThrownBy(() -> service.enviarEmailRedefinicaoSenha("a@example.com", "t"))
                .isInstanceOf(RuntimeException.class).hasMessageNotContaining("smtp interno");
    }

    @Test
    @Disabled("BUG-14: falha de SMTP na confirmacao nao e tratada (so captura IllegalArgumentException)")
    void falhaDeSmtpNaConfirmacaoDeveVirarExcecaoDoProjeto() {
        doThrow(new MailSendException("smtp interno")).when(mailSender).send(any(SimpleMailMessage.class));
        assertThatThrownBy(() -> service.enviarEmailConfirmacaoCadastro("a@example.com", "Ana", "t"))
                .isNotInstanceOf(MailException.class);
    }

    @Test
    @Disabled("BUG-21: e-mail de confirmacao sai sem remetente (falta setFrom)")
    void confirmacaoDeveTerRemetente() {
        service.enviarEmailConfirmacaoCadastro("a@example.com", "Ana", "t");
        assertThat(enviada().getFrom()).isEqualTo(REMETENTE);
    }
}
