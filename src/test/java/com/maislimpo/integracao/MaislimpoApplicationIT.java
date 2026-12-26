package com.maislimpo.integracao;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

class MaislimpoApplicationIT extends IntegracaoBase {

    @Autowired
    private Environment ambiente;
    @Autowired
    private RequestMappingHandlerMapping requestMappingHandlerMapping;

    @Test
    void aplicacaoSobeComPostgresRealECriaAsTabelas() {
        assertThat(usuarios.count()).isZero();
        assertThat(denuncias.count()).isZero();
        assertThat(lembrarTokens.count()).isZero();
    }

    @Test
    void smtpTemLimiteDeTempo() {
        for (String chave : new String[] { "connectiontimeout", "timeout", "writetimeout" }) {
            assertThat(ambiente.getProperty("spring.mail.properties.mail.smtp." + chave, Integer.class))
                    .as(chave).isBetween(1, 10_000);
        }
    }

    @Test
    void sqlNaoVaiParaOConsolePorPadrao() {
        assertThat(ambiente.getProperty("spring.jpa.show-sql", Boolean.class)).isFalse();
    }

    @Test
    void todoEndpointChamadoPeloFrontExisteNoBackend() throws Exception {
        Set<String> backend = requestMappingHandlerMapping.getHandlerMethods().keySet().stream()
                .flatMap(info -> info.getPatternValues().stream()).collect(Collectors.toSet());
        Set<String> front = new TreeSet<>();
        Pattern chamada = Pattern.compile("(?:fetch\\(|location\\.href = )['\"`](?:http://localhost:8080)?(/(?:usuario|denuncias)[^'\"`?]*)");
        for (Resource js : new PathMatchingResourcePatternResolver().getResources("classpath:static/js/*.js")) {
            Matcher m = chamada.matcher(js.getContentAsString(StandardCharsets.UTF_8));
            while (m.find()) {
                front.add(m.group(1));
            }
        }
        assertThat(front).isNotEmpty();
        assertThat(backend).containsAll(front);
    }
}
