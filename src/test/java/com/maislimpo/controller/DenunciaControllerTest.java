package com.maislimpo.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.maislimpo.entity.Denuncia;
import com.maislimpo.entity.Usuario;
import com.maislimpo.service.DenunciaService;
import com.maislimpo.service.UsuarioService;

@WebMvcTest(DenunciaController.class)
@ActiveProfiles("test")
class DenunciaControllerTest {

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private DenunciaService denuncias;
    @MockitoBean
    private UsuarioService usuarios;

    private ResultActions postar(String json) throws Exception {
        return mvc.perform(post("/denuncias").contentType(MediaType.APPLICATION_JSON).content(json));
    }

    @Test
    void registraDenuncia() throws Exception {
        Usuario autor = new Usuario();
        when(usuarios.buscarUsuarioPorId(1L)).thenReturn(autor);
        postar("{\"usuarioId\":1,\"nomePraia\":\"Gonzaga\",\"textoDenuncia\":\"lixo\"}").andExpect(status().isOk());
        verify(denuncias).registrarNovaDenuncia(autor, "Gonzaga", "lixo");
    }

    @Test
    void recusaSemUsuarioInexistenteOuDadosInvalidos() throws Exception {
        postar("{\"nomePraia\":\"Gonzaga\"}").andExpect(status().isBadRequest());
        postar("{\"usuarioId\":9}").andExpect(status().isNotFound());
        when(usuarios.buscarUsuarioPorId(1L)).thenReturn(new Usuario());
        when(denuncias.registrarNovaDenuncia(any(), any(), any())).thenThrow(new IllegalArgumentException("vazio"));
        postar("{\"usuarioId\":1}").andExpect(status().isBadRequest());
    }

    @Test
    void listaConverteParaDtoSemDadosSensiveis() throws Exception {
        Usuario autor = new Usuario();
        autor.setEmail("a@example.com");
        autor.setSenha("hash");
        when(denuncias.buscarTodasAsDenuncias())
                .thenReturn(List.of(new Denuncia(1L, "lixo", LocalDateTime.now(), "Gonzaga", autor)));
        mvc.perform(get("/denuncias")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nomePraia").value("Gonzaga"))
                .andExpect(jsonPath("$[0].usuario").doesNotExist())
                .andExpect(jsonPath("$[0].senha").doesNotExist());
    }

    @Test
    void falhaAoListarRetorna500SemDetalhes() throws Exception {
        when(denuncias.buscarTodasAsDenuncias()).thenThrow(new IllegalStateException("interno"));
        mvc.perform(get("/denuncias")).andExpect(status().isInternalServerError()).andExpect(content().string(""));
    }
}
