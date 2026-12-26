package com.maislimpo.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.maislimpo.entity.Denuncia;
import com.maislimpo.entity.Usuario;
import com.maislimpo.repository.DenunciaRepository;

@ExtendWith(MockitoExtension.class)
class DenunciaServiceTest {

    @Mock
    private DenunciaRepository repository;
    @InjectMocks
    private DenunciaService service;

    @Test
    void registraDenunciaComTextoSemEspacosNasPontasEDataAtual() {
        when(repository.save(any())).thenAnswer(chamada -> chamada.getArgument(0));
        Usuario autor = new Usuario();

        Denuncia salva = service.registrarNovaDenuncia(autor, " Gonzaga ", " lixo ");

        assertThat(salva.getNomePraia()).isEqualTo("Gonzaga");
        assertThat(salva.getTextoDenuncia()).isEqualTo("lixo");
        assertThat(salva.getUsuario()).isSameAs(autor);
        assertThat(salva.getDataHoraDenuncia()).isNotNull();
    }

    @Test
    void recusaAutorNulo() {
        assertThatThrownBy(() -> service.registrarNovaDenuncia(null, "Gonzaga", "lixo"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "   " })
    void recusaPraiaOuTextoVazios(String vazio) {
        Usuario autor = new Usuario();
        assertThatThrownBy(() -> service.registrarNovaDenuncia(autor, vazio, "lixo"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.registrarNovaDenuncia(autor, "Gonzaga", vazio))
                .isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void buscas() {
        Denuncia denuncia = new Denuncia();
        when(repository.findAll()).thenReturn(List.of(denuncia));
        when(repository.findByUsuarioId(7L)).thenReturn(List.of(denuncia));
        when(repository.findById(1L)).thenReturn(Optional.of(denuncia));
        when(repository.findById(2L)).thenReturn(Optional.empty());

        assertThat(service.buscarTodasAsDenuncias()).containsExactly(denuncia);
        assertThat(service.buscarDenunciasPorUsuario(7L)).containsExactly(denuncia);
        assertThat(service.buscarDenunciaPorId(1L)).isSameAs(denuncia);
        assertThatThrownBy(() -> service.buscarDenunciaPorId(2L)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void deletaSomenteSeExistir() {
        when(repository.existsById(1L)).thenReturn(true);
        service.deletarDenuncia(1L);
        verify(repository).deleteById(1L);
    }

    @Test
    void deletarInexistenteLancaErro() {
        assertThatThrownBy(() -> service.deletarDenuncia(2L)).isInstanceOf(IllegalArgumentException.class);
        verify(repository, never()).deleteById(anyLong());
    }
}
