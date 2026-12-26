package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** S10-02: consultas filtradas por produto mestre no {@link StockDAOSQL}. */
class HistoricoProdutoMestreDAOSQLTest extends PersistenciaBase {

    private static final LocalDateTime QUANDO = LocalDateTime.of(2026, 12, 1, 9, 0, 0);

    @Test
    void entradasPorFornecedorESaidasDoProduto() {
        Utilizador gestor = guardarUtilizador("gestor", Perfil.GESTOR);
        for (String nif : new String[]{"PT1", "PT2"}) {
            Fornecedor fornecedor = guardarFornecedor(nif);
            stockDAO.registarEntrada(fornecedor, List.of(new MovimentoStock(TipoMovimento.ENTRADA, 100, QUANDO,
                    gestor, new Artigo(0, "Toalha", "un", 0))));
        }
        Artigo mestre = artigo("Toalha");
        stockDAO.registarSaidas(List.of(new MovimentoStock(TipoMovimento.SAIDA, 30, QUANDO, gestor, mestre,
                "Rasgadas")));

        List<MovimentoStock> entradas = stockDAO.listarEntradas(mestre.getId());
        assertEquals(200, MovimentoStock.somarQuantidades(entradas));
        assertEquals(100, MovimentoStock.somarPorFornecedor(entradas).get("Fornecedor PT1"));
        assertEquals(100, MovimentoStock.somarPorFornecedor(entradas).get("Fornecedor PT2"));
        assertEquals(30, MovimentoStock.somarQuantidades(stockDAO.listarSaidas(mestre.getId())));
        assertEquals(170, artigo("Toalha").getQuantidadeAtual());
    }
}
