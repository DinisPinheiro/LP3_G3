package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.*;
import com.hotel4you.hotel4you.Model.enums.EstadoReserva;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** O cancelamento com check-in guarda a reserva, o cartão e o stock na mesma transação. */
class CancelamentoPersistenciaTest extends PersistenciaBase {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 12, 1, 15, 30);

    private Reserva reserva;
    private Utilizador rececionista;

    @BeforeEach
    void guardarReservaComCheckIn() throws SQLException {
        Quarto quarto = guardarQuarto(201, TipoQuarto.DUPLO);
        guardarArtigo("Toalhas", 10);
        guardarArtigo("Champô", 20);
        bd.executar("UPDATE dbo.Artigo SET Consumivel = 1 WHERE Nome = 'Champô'");
        quarto = quartoDAO.procurarPorId(quarto.getId()).orElseThrow();
        quarto.definirProduto(new ProdutoQuarto(artigo("Toalhas"), 2));
        quarto.definirProduto(new ProdutoQuarto(artigo("Champô"), 3));
        quartoDAO.atualizar(quarto);
        LocalDate entrada = LocalDate.of(2026, 12, 1);
        reserva = reservaDAO.inserir(new Reserva(0, guardarCliente("Maria", "PT1"), quarto, entrada,
                entrada.plusDays(2)));
        reserva = lida();
        CartaoMagnetico cartao = cartaoDAO.inserir(new CartaoMagnetico(cartaoDAO.proximoNumero(), false));
        reserva.fazerCheckIn(cartao, AGORA, stockDAO.listarArtigos());
        reservaDAO.atualizar(reserva);
        rececionista = guardarUtilizador("rececao", Perfil.RECECIONISTA);
    }

    private Reserva lida() {
        return reservaDAO.procurarPorId(reserva.getId()).orElseThrow();
    }

    @Test
    void guardaEstadoCartaoStockEQuartoLivre() {
        Reserva emCheckIn = lida();
        List<MovimentoStock> consumos = emCheckIn.cancelar(AGORA, stockDAO.listarArtigos(), rececionista);

        reservaDAO.cancelar(emCheckIn, EstadoReserva.CHECK_IN, consumos);

        assertEquals(EstadoReserva.CANCELADA, lida().getEstado());
        assertFalse(lida().getCartao().isAtivo());
        assertEquals(10, artigo("Toalhas").getQuantidadeDisponivel());
        assertEquals(17, artigo("Champô").getQuantidadeAtual());
        assertEquals(1, stockDAO.listarSaidas().size());
        assertFalse(reservaDAO.existeSobreposicao(emCheckIn.getQuarto().getId(), emCheckIn.getDataEntrada(),
                emCheckIn.getDataSaida()));
    }

    @Test
    void seOStockFalharNadaFicaGuardado() throws SQLException {
        Reserva emCheckIn = lida();
        List<MovimentoStock> consumos = emCheckIn.cancelar(AGORA, stockDAO.listarArtigos(), rececionista);
        // O utilizador do movimento deixa de existir: a gravação do movimento falha a meio da transação.
        bd.executar("DELETE FROM dbo.Utilizador WHERE Username = 'rececao'");

        assertThrows(DAOException.class,
                () -> reservaDAO.cancelar(emCheckIn, EstadoReserva.CHECK_IN, consumos));

        assertEquals(EstadoReserva.CHECK_IN, lida().getEstado());
        assertTrue(lida().getCartao().isAtivo());
        assertEquals(20, artigo("Champô").getQuantidadeAtual());
    }
}
