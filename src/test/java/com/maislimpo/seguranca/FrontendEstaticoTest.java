package com.maislimpo.seguranca;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/** Le os arquivos JS como texto, sem abrir navegador. */
class FrontendEstaticoTest {

    @Test
    @Disabled("BUG-4: relatorios.js coloca o texto da denuncia em innerHTML sem escape (XSS armazenado)")
    void relatoriosNaoDeveMontarHtmlComDadosDoUsuario() throws IOException {
        String js = new ClassPathResource("static/js/relatorios.js").getContentAsString(StandardCharsets.UTF_8);
        assertThat(js).doesNotContainPattern("innerHTML\\s*=\\s*`[^`]*\\$\\{denuncia\\.");
    }

    @Test
    @Disabled("BUG-19: URLs fixas em http://localhost:8080 impedem o uso em outro endereco")
    void frontDeveUsarUrlsRelativas() throws IOException {
        for (Resource js : new PathMatchingResourcePatternResolver().getResources("classpath:static/js/*.js")) {
            assertThat(js.getContentAsString(StandardCharsets.UTF_8)).as(js.getFilename())
                    .doesNotContain("http://localhost:8080");
        }
    }
}
