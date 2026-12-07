package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.Model.enums.EstadoReserva;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.Vista;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S8-01: um produto novo acrescentado à configuração de um tipo de quarto dá baixa no stock no check-in,
 * como os que já lá estavam, também nos quartos com equipamentos próprios (exceções). No check-out os
 * produtos voltam ao stock, exceto os consumíveis. As regras estão no model (Quarto, Reserva, Artigo).
 */
class BaixaStockProdutosNovosTest {

    private static final BigDecimal PRECO = new BigDecimal("80.00");

    private final LocalDateTime checkIn = LocalDateTime.of(2026, 12, 6, 15, 0);
    private final Utilizador rececionista = Utilizador.novo("rececao", "rececao123", "Ana", Perfil.RECECIONISTA);

    private Artigo toalha;      // produto que já estava no tipo
    private Artigo roupao;      // produto novo no tipo
    private Artigo champo;      // consumível
    private ConfiguracaoTipoQuarto antes;
    private ConfiguracaoTipoQuarto depois;

    @BeforeEach
    void preparar() {
        toalha = new Artigo(1, "Toalha", "un", 10);
        roupao = new Artigo(2, "Roupão", "un", 5);
        champo = new Artigo(3, "Champô", "un", 20);
        champo.setConsumivel(true);
        antes = new ConfiguracaoTipoQuarto(TipoQuarto.DUPLO, PRECO, List.of(), List.of(new ProdutoQuarto(toalha, 2)));
        depois = new ConfiguracaoTipoQuarto(TipoQuarto.DUPLO, PRECO, List.of(),
                List.of(new ProdutoQuarto(toalha, 2), new ProdutoQuarto(roupao, 1)));
    }

    private static Quarto quarto(int numero) {
        return new Quarto(numero, numero, 2, "", TipoQuarto.DUPLO, PRECO, Vista.NENHUMA, true);
    }

    /** Quarto marcado como exceção (como os que ficaram assim com o script da S6-09). */
    private Quarto excecaoComToalhas() {
        Quarto quarto = quarto(201);
        quarto.personalizarEquipamentos(List.of(), List.of(new ProdutoQuarto(toalha, 2)));
        return quarto;
    }

    private static int quantidade(Quarto quarto, Artigo artigo) {
        return quarto.getProdutos().stream().filter(p -> p.getArtigo().getId() == artigo.getId())
                .mapToInt(ProdutoQuarto::getQuantidade).findFirst().orElse(0);
    }

    private static Reserva reservaPendente(Quarto quarto) {
        LocalDate entrada = LocalDate.of(2026, 12, 6);
        return new Reserva(1, new Cliente(1, "Maria Silva", "123456789", ""), quarto, entrada, entrada.plusDays(2));
    }

    // ---- o produto novo chega aos quartos -------------------------------------------------------------

    @Test
    void quartoQueHerdaRecebeOProdutoNovo() {
        Quarto quarto = quarto(202);
        quarto.herdarEquipamentos(antes);

        assertTrue(quarto.aplicarConfiguracao(antes, depois));

        assertEquals(1, quantidade(quarto, roupao));
        assertFalse(quarto.isEquipamentosPersonalizados());
    }

    @Test
    void quartoExcecaoRecebeOProdutoNovoEContinuaExcecao() {
        Quarto quarto = excecaoComToalhas();

        assertTrue(quarto.aplicarConfiguracao(antes, depois));

        assertEquals(1, quantidade(quarto, roupao));
        assertEquals(2, quantidade(quarto, toalha));
        assertTrue(quarto.isEquipamentosPersonalizados());
    }

    @Test
    void excecaoNaoRecebeDeVoltaUmProdutoQueOGestorLheTirou() {
        ConfiguracaoTipoQuarto comChampo = new ConfiguracaoTipoQuarto(TipoQuarto.DUPLO, PRECO, List.of(),
                List.of(new ProdutoQuarto(toalha, 2), new ProdutoQuarto(champo, 1)));
        ConfiguracaoTipoQuarto comRoupao = new ConfiguracaoTipoQuarto(TipoQuarto.DUPLO, PRECO, List.of(),
                List.of(new ProdutoQuarto(toalha, 2), new ProdutoQuarto(champo, 1), new ProdutoQuarto(roupao, 1)));
        Quarto quarto = excecaoComToalhas();   // o champô do tipo foi tirado deste quarto

        quarto.aplicarConfiguracao(comChampo, comRoupao);

        assertEquals(0, quantidade(quarto, champo));
        assertEquals(1, quantidade(quarto, roupao));
    }

    @Test
    void excecaoQueJaTemOProdutoNovoMantemASuaQuantidade() {
        Quarto quarto = quarto(203);
        quarto.personalizarEquipamentos(List.of(), List.of(new ProdutoQuarto(roupao, 3)));

        assertFalse(quarto.aplicarConfiguracao(antes, depois));

        assertEquals(3, quantidade(quarto, roupao));
    }

    @Test
    void tipoSemConfiguracaoAnteriorTrataTodosOsProdutosComoNovos() {
        Quarto quarto = quarto(204);
        quarto.personalizarEquipamentos(List.of(), List.of());

        assertTrue(quarto.aplicarConfiguracao(null, depois));

        assertEquals(2, quantidade(quarto, toalha));
        assertEquals(1, quantidade(quarto, roupao));
    }

    // ---- baixa no check-in e regresso ao stock -------------------------------------------------------

    @Test
    void checkInDaBaixaDoProdutoNovoEDoExistente() {
        Quarto quarto = excecaoComToalhas();
        quarto.aplicarConfiguracao(antes, depois);
        Reserva reserva = reservaPendente(quarto);

        reserva.fazerCheckIn(new CartaoMagnetico(1001, false), checkIn, List.of(toalha, roupao, champo));

        assertEquals(8, toalha.getQuantidadeDisponivel());
        assertEquals(4, roupao.getQuantidadeDisponivel());
        assertEquals(10, toalha.getQuantidadeAtual(), "o stock real só muda nos consumíveis, no check-out");
        assertEquals(5, roupao.getQuantidadeAtual());
    }

    @Test
    void semAMudancaDoTipoOProdutoNovoNaoDavaBaixa() {
        Quarto quarto = excecaoComToalhas();          // o defeito: exceção sem o produto novo
        Reserva reserva = reservaPendente(quarto);

        reserva.fazerCheckIn(new CartaoMagnetico(1001, false), checkIn, List.of(toalha, roupao));

        assertEquals(8, toalha.getQuantidadeDisponivel());
        assertEquals(5, roupao.getQuantidadeDisponivel());
    }

    @Test
    void checkOutDevolveOProdutoNovoMasNaoOConsumivel() {
        ConfiguracaoTipoQuarto comChampo = new ConfiguracaoTipoQuarto(TipoQuarto.DUPLO, PRECO, List.of(),
                List.of(new ProdutoQuarto(toalha, 2), new ProdutoQuarto(roupao, 1), new ProdutoQuarto(champo, 2)));
        Quarto quarto = excecaoComToalhas();
        quarto.aplicarConfiguracao(antes, comChampo);
        Reserva reserva = reservaPendente(quarto);
        List<Artigo> stock = List.of(toalha, roupao, champo);
        reserva.fazerCheckIn(new CartaoMagnetico(1001, false), checkIn, stock);
        assertEquals(18, champo.getQuantidadeDisponivel());

        List<MovimentoStock> consumos = reserva.fazerCheckOut(checkIn.plusDays(2), stock, rececionista);

        assertEquals(10, toalha.getQuantidadeDisponivel());
        assertEquals(5, roupao.getQuantidadeDisponivel());
        assertEquals(1, consumos.size());
        assertEquals(champo, consumos.get(0).getArtigo());
        assertEquals(2, consumos.get(0).getQuantidade());
    }

    @Test
    void cancelarUmaReservaPendenteNaoMexeNoStock() {
        Quarto quarto = excecaoComToalhas();
        quarto.aplicarConfiguracao(antes, depois);
        Reserva reserva = reservaPendente(quarto);

        reserva.cancelar();

        assertEquals(EstadoReserva.CANCELADA, reserva.getEstado());
        assertEquals(10, toalha.getQuantidadeDisponivel());
        assertEquals(5, roupao.getQuantidadeDisponivel());
    }
}
