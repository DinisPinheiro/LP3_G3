package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Controller.CheckInCheckOutController;
import com.hotel4you.hotel4you.Controller.GestaoQuartosController;
import com.hotel4you.hotel4you.Controller.Sessao;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.ProdutoQuarto;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.Vista;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S8-01 com a base de dados: o caso do defeito reproduzido com o mesmo fluxo da aplicação (configuração do
 * tipo, check-in e check-out pelos controllers) e a correção dos quartos já guardados feita pelo script
 * {@code DATABASE/EsquemaDB_S8_baixa_stock_produtos_novos.sql}.
 */
class BaixaStockProdutosNovosPersistenciaTest extends PersistenciaBase {

    private static final Path SCRIPT = Path.of("DATABASE", "EsquemaDB_S8_baixa_stock_produtos_novos.sql");
    private static final BigDecimal PRECO = new BigDecimal("80.00");

    private Sessao sessao;
    private GestaoQuartosController quartos;
    private CheckInCheckOutController checkIn;
    private Artigo toalha;

    @BeforeEach
    void preparar() throws SQLException {
        sessao = new Sessao();
        sessao.iniciar(guardarUtilizador("gestor1", Perfil.GESTOR));
        quartos = new GestaoQuartosController(quartoDAO, equipamentoDAO, new SuplementoVistaDAOSQL(), stockDAO,
                new ConfiguracaoTipoQuartoDAOSQL(), sessao);
        checkIn = new CheckInCheckOutController(reservaDAO, cartaoDAO, stockDAO, sessao);
        toalha = guardarArtigo("Toalha", 10);
        quartos.guardarConfiguracaoTipo(TipoQuarto.DUPLO, PRECO, List.of(), List.of(new ProdutoQuarto(toalha, 2)));
    }

    private Reserva reservaNoQuarto(Quarto quarto, String nif) {
        Cliente cliente = guardarCliente("Cliente " + nif, nif);
        LocalDate hoje = LocalDate.now();
        return reservaDAO.inserir(new Reserva(0, cliente, quartoDAO.procurarPorId(quarto.getId()).orElseThrow(),
                hoje, hoje.plusDays(2)));
    }

    private int produtoNoQuarto(Quarto quarto, String nome) {
        return quartoDAO.procurarPorId(quarto.getId()).orElseThrow().getProdutos().stream()
                .filter(p -> p.getArtigo().getNome().equals(nome))
                .mapToInt(ProdutoQuarto::getQuantidade).findFirst().orElse(0);
    }

    @Test
    void produtoNovoDoTipoDaBaixaNoCheckInMesmoNumQuartoMarcadoComoExcecao() throws SQLException {
        Quarto quarto = quartos.criarQuartoDoTipo(201, "", TipoQuarto.DUPLO, Vista.NENHUMA, null, null, null);
        // Como os quartos que já existiam antes da S6-09: ficaram como exceção por omissão.
        bd.executar("UPDATE dbo.Quarto SET EquipamentosPersonalizados = 1 WHERE Numero = 201");
        Artigo roupao = guardarArtigo("Roupao", 5);

        int alterados = quartos.guardarConfiguracaoTipo(TipoQuarto.DUPLO, PRECO, List.of(),
                List.of(new ProdutoQuarto(toalha, 2), new ProdutoQuarto(roupao, 1)));
        Reserva reserva = reservaNoQuarto(quarto, "PT1");
        checkIn.fazerCheckIn(reserva.getId());

        assertEquals(1, alterados);
        assertEquals(8, artigo("Toalha").getQuantidadeDisponivel(), "produto que já existia");
        assertEquals(4, artigo("Roupao").getQuantidadeDisponivel(), "produto novo");

        checkIn.fazerCheckOut(reserva.getId());

        assertEquals(10, artigo("Toalha").getQuantidadeDisponivel());
        assertEquals(5, artigo("Roupao").getQuantidadeDisponivel());
    }

    @Test
    void scriptVoltaAPorAHerdarOsQuartosQueFicaramComoExcecaoSemNadaDeSeu() throws SQLException, IOException {
        Artigo roupao = guardarArtigo("Roupao", 5);
        guardarArtigo("Almofada extra", 4);
        Artigo almofada = artigo("Almofada extra");
        // O defeito na base de dados: o tipo já tem o roupão, mas os quartos marcados como exceção não.
        bd.executar("INSERT INTO dbo.ConfigTipoQuarto_Produto (Tipo, IdArtigo, Quantidade) VALUES ('DUPLO', "
                + roupao.getId() + ", 1)");
        Quarto semNadaDeSeu = quartos.criarQuartoDoTipo(201, "", TipoQuarto.DUPLO, Vista.NENHUMA, null, null, null);
        Quarto excecaoVerdadeira = quartos.criarQuartoDoTipo(202, "", TipoQuarto.DUPLO, Vista.NENHUMA, null,
                List.of(), List.of(new ProdutoQuarto(toalha, 2), new ProdutoQuarto(almofada, 1)));
        bd.executar("DELETE FROM dbo.QuartoProduto WHERE IdArtigo = " + roupao.getId(),
                "UPDATE dbo.Quarto SET EquipamentosPersonalizados = 1, PrecoPersonalizado = 1");

        correrCorrecaoDoScript();

        Quarto corrigido = quartoDAO.procurarPorId(semNadaDeSeu.getId()).orElseThrow();
        assertFalse(corrigido.isEquipamentosPersonalizados());
        assertFalse(corrigido.isPrecoPersonalizado());
        assertEquals(1, produtoNoQuarto(semNadaDeSeu, "Roupao"));
        assertEquals(2, produtoNoQuarto(semNadaDeSeu, "Toalha"));

        Quarto excecao = quartoDAO.procurarPorId(excecaoVerdadeira.getId()).orElseThrow();
        assertTrue(excecao.isEquipamentosPersonalizados(), "tem uma almofada que o tipo não tem");
        assertEquals(1, produtoNoQuarto(excecaoVerdadeira, "Almofada extra"));

        Reserva reserva = reservaNoQuarto(semNadaDeSeu, "PT2");
        checkIn.fazerCheckIn(reserva.getId());
        assertEquals(4, artigo("Roupao").getQuantidadeDisponivel());
    }

    /** Corre a parte do script que corrige os quartos (entre BEGIN TRANSACTION e COMMIT TRANSACTION). */
    private void correrCorrecaoDoScript() throws IOException, SQLException {
        String script = Files.readString(SCRIPT, StandardCharsets.UTF_8).replace("\r", "");
        String correcao = script.substring(script.indexOf("BEGIN TRANSACTION;") + "BEGIN TRANSACTION;".length(),
                script.indexOf("COMMIT TRANSACTION;"));
        StringBuilder semComentarios = new StringBuilder();
        for (String linha : correcao.split("\n")) {
            if (!linha.trim().startsWith("--")) {
                semComentarios.append(linha).append('\n');
            }
        }
        List<String> instrucoes = new ArrayList<>();
        for (String instrucao : semComentarios.toString().split(";")) {
            if (!instrucao.isBlank()) {
                instrucoes.add(instrucao.trim());
            }
        }
        bd.executar(instrucoes.toArray(new String[0]));
    }
}
