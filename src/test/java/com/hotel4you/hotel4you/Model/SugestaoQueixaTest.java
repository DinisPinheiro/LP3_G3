package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.Model.enums.EstadoSugestao;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.TipoSugestao;
import com.hotel4you.hotel4you.Model.enums.Vista;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** S8-02: regras das sugestões e queixas (registo e mudança de estado), no model. */
class SugestaoQueixaTest {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 6, 10, 30);

    private final Cliente maria = new Cliente(1, "Maria Silva", "123456789", "");
    private final Cliente rui = new Cliente(2, "Rui Costa", "234567890", "");
    private final Utilizador rececionista = new Utilizador(5, "rececao", "x", "Ana Rececao", Perfil.RECECIONISTA, true);
    private final Utilizador gestor = new Utilizador(6, "gestor", "x", "Paulo Gestor", Perfil.GESTOR, true);

    private Reserva reservaDe(Cliente cliente) {
        Quarto quarto = new Quarto(1, 201, 2, "", TipoQuarto.DUPLO, new BigDecimal("80.00"), Vista.NENHUMA, true);
        LocalDate entrada = LocalDate.of(2026, 12, 1);
        return new Reserva(7, cliente, quarto, entrada, entrada.plusDays(2));
    }

    private SugestaoQueixa queixa() {
        return SugestaoQueixa.registar(TipoSugestao.RECLAMACAO, maria, reservaDe(maria), "  Ar condicionado avariado  ",
                rececionista, AGORA);
    }

    @Test
    void registoNovoFicaAbertoComClienteReservaEQuemRegistou() {
        SugestaoQueixa queixa = queixa();

        assertEquals(EstadoSugestao.ABERTA, queixa.getEstado());
        assertEquals("Ar condicionado avariado", queixa.getDescricao());
        assertEquals(maria, queixa.getCliente());
        assertEquals(7, queixa.getIdReserva());
        assertEquals(5, queixa.getIdRegistadaPor());
        assertEquals("Ana Rececao", queixa.getRegistadaPor());
        assertEquals(AGORA, queixa.getDataHora());
        assertFalse(queixa.estaTratada());
    }

    @Test
    void sugestaoSemReservaEAceite() {
        SugestaoQueixa sugestao = SugestaoQueixa.registar(TipoSugestao.SUGESTAO, rui, null,
                "Mais opções vegetarianas", rececionista, AGORA);

        assertNull(sugestao.getIdReserva());
    }

    @Test
    void tipoClienteEDescricaoSaoObrigatorios() {
        assertThrows(IllegalArgumentException.class, () ->
                SugestaoQueixa.registar(null, maria, null, "Texto válido", rececionista, AGORA));
        assertThrows(IllegalArgumentException.class, () ->
                SugestaoQueixa.registar(TipoSugestao.SUGESTAO, null, null, "Texto válido", rececionista, AGORA));
        IllegalArgumentException curta = assertThrows(IllegalArgumentException.class, () ->
                SugestaoQueixa.registar(TipoSugestao.SUGESTAO, maria, null, "  ok  ", rececionista, AGORA));
        assertTrue(curta.getMessage().contains("pelo menos " + SugestaoQueixa.MIN_DESCRICAO));
        assertThrows(IllegalArgumentException.class, () -> SugestaoQueixa.registar(TipoSugestao.SUGESTAO, maria,
                null, "a".repeat(SugestaoQueixa.MAX_DESCRICAO + 1), rececionista, AGORA));
    }

    @Test
    void reservaTemDeSerDoMesmoCliente() {
        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class, () ->
                SugestaoQueixa.registar(TipoSugestao.RECLAMACAO, maria, reservaDe(rui), "Quarto sujo", rececionista,
                        AGORA));

        assertTrue(erro.getMessage().contains("não é de Maria Silva"));
    }

    @Test
    void abertaPassaAEmAnaliseMasSoUmaVez() {
        SugestaoQueixa queixa = queixa();

        queixa.colocarEmAnalise();

        assertEquals(EstadoSugestao.EM_ANALISE, queixa.getEstado());
        assertThrows(IllegalStateException.class, queixa::colocarEmAnalise);
    }

    @Test
    void marcarComoTratadaGuardaQuandoEQuem() {
        SugestaoQueixa queixa = queixa();
        queixa.colocarEmAnalise();

        queixa.marcarComoTratada(gestor, AGORA.plusHours(2));

        assertTrue(queixa.estaTratada());
        assertEquals(EstadoSugestao.RESOLVIDA, queixa.getEstado());
        assertEquals(AGORA.plusHours(2), queixa.getDataTratamento());
        assertEquals(6, queixa.getIdTratadaPor());
        assertEquals("Paulo Gestor", queixa.getTratadaPor());
    }

    @Test
    void abertaPodeSerTratadaDiretamenteMasNaoDuasVezes() {
        SugestaoQueixa queixa = queixa();
        queixa.marcarComoTratada(gestor, AGORA);

        assertThrows(IllegalStateException.class, () -> queixa.marcarComoTratada(gestor, AGORA));
        assertThrows(IllegalStateException.class, queixa::colocarEmAnalise);
    }

    @Test
    void filtrosPorTipoEEstado() {
        SugestaoQueixa queixa = queixa();

        assertTrue(queixa.corresponde(null, null));
        assertTrue(queixa.corresponde(TipoSugestao.RECLAMACAO, EstadoSugestao.ABERTA));
        assertFalse(queixa.corresponde(TipoSugestao.SUGESTAO, null));
        assertFalse(queixa.corresponde(null, EstadoSugestao.RESOLVIDA));
    }
}
