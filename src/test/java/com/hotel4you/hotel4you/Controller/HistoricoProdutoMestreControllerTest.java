package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.StockDAOMemoria;
import com.hotel4you.hotel4you.Model.*;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.Vista;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** S10-02: total, saídas e reposição sobre o produto mestre. */
class HistoricoProdutoMestreControllerTest {

    private StockDAOMemoria dao;
    private GestaoStockController controller;
    private Utilizador gestor;

    @BeforeEach
    void preparar() {
        dao = new StockDAOMemoria();
        gestor = Utilizador.novo("gestor", "gestor123", "Gestor", Perfil.GESTOR);
        Sessao sessao = new Sessao();
        sessao.iniciar(gestor);
        controller = new GestaoStockController(dao, sessao);
        entrada("A", "PT1", 100);
        entrada("B", "PT2", 100);
    }

    private void entrada(String fornecedor, String nif, int quantidade) {
        MovimentoStock movimento = new MovimentoStock(TipoMovimento.ENTRADA, quantidade, LocalDateTime.now(),
                gestor, new Artigo(0, "Toalha", "un", 0));
        dao.registarEntrada(new Fornecedor(0, fornecedor, nif, ""), List.of(movimento));
    }

    private Artigo mestre() {
        return dao.listarArtigos().get(0);
    }

    @Test
    void totalJuntaAsEntradasDosDoisFornecedores() {
        List<MovimentoStock> entradas = dao.listarEntradas(mestre().getId());

        assertEquals(1, dao.listarArtigos().size());
        assertEquals(200, mestre().getQuantidadeAtual());
        assertEquals(200, MovimentoStock.somarQuantidades(entradas));
        assertEquals(100, MovimentoStock.somarPorFornecedor(entradas).get("A"));
        assertEquals(100, MovimentoStock.somarPorFornecedor(entradas).get("B"));
        assertEquals("Entradas: A 100; B 100; total 200 | Saídas e consumos: 0",
                controller.resumoHistorico(mestre().getId()));
    }

    @Test
    void saidasFicamNoHistoricoDoProdutoMestre() {
        dao.registarSaidas(List.of(new MovimentoStock(TipoMovimento.SAIDA, 30, LocalDateTime.now(), gestor,
                mestre(), "Toalhas rasgadas")));

        assertEquals(170, mestre().getQuantidadeAtual());
        assertEquals(30, MovimentoStock.somarQuantidades(dao.listarSaidas(mestre().getId())));
        assertEquals(3, controller.consultarMovimentos(mestre().getId()).size());
    }

    @Test
    void baixaEReposicaoDaReservaSaoNoTotalDoProdutoMestre() {
        Quarto quarto = new Quarto(1, 205, 2, "", TipoQuarto.DUPLO, new BigDecimal("80.00"), Vista.NENHUMA, true);
        quarto.definirProduto(new ProdutoQuarto(mestre(), 150));   // mais do que um só fornecedor entregou
        Reserva reserva = new Reserva(1, new Cliente(1, "Maria", "PT9", "910000000"), quarto,
                LocalDate.now(), LocalDate.now().plusDays(1));
        List<Artigo> stock = dao.listarArtigos();

        reserva.fazerCheckIn(new CartaoMagnetico(1001, false), LocalDateTime.now(), stock);
        assertEquals(50, stock.get(0).getQuantidadeDisponivel());

        reserva.cancelar(LocalDateTime.now(), stock, gestor);
        assertEquals(200, stock.get(0).getQuantidadeDisponivel());
        assertEquals(200, stock.get(0).getQuantidadeAtual());
    }
}
