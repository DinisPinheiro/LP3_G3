package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.Vista;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Base dos testes de persistência (S7-04, S8-06): cada teste corre numa <b>base de dados de teste isolada da de
 * produção</b>, criada de raiz pelo script SQL {@code src/test/resources/db/esquema_teste.sql} (H2 em memória) e
 * apagada no fim, por isso os testes passam em qualquer computador e nunca mexem nos dados reais. Opcionalmente,
 * com {@code -Dh4y.bd=sqlserver}, correm no SQL Server dentro de uma transação que nunca é gravada (ver
 * {@link BaseDadosTeste#criar(String)} e {@link BaseDadosSqlServer}).
 * <p>
 * Tem os DAO de SQL Server (os mesmos que a aplicação usa) e métodos para guardar os dados de que um teste
 * precisa para respeitar as chaves estrangeiras (um quarto para a reserva, um utilizador para o fornecedor, ...).
 */
abstract class PersistenciaBase {

    protected final ClienteDAO clienteDAO = new ClienteDAOSQL();
    protected final QuartoDAO quartoDAO = new QuartoDAOSQL();
    protected final EquipamentoDAO equipamentoDAO = new EquipamentoDAOSQL();
    protected final ServicoDAO servicoDAO = new ServicoDAOSQL();
    protected final FornecedorDAO fornecedorDAO = new FornecedorDAOSQL();
    protected final UtilizadorDAO utilizadorDAO = new UtilizadorDAOSQL();
    protected final CartaoDAO cartaoDAO = new CartaoDAOSQL();
    protected final ReservaDAO reservaDAO = new ReservaDAOSQL();
    protected final StockDAO stockDAO = new StockDAOSQL();

    /** Base de dados de teste deste teste (nova a cada teste). */
    protected BaseDadosTeste bd;

    @BeforeEach
    void criarBaseDeDadosDeTeste() throws SQLException {
        bd = BaseDadosTeste.criar(getClass().getSimpleName());
    }

    @AfterEach
    void apagarBaseDeDadosDeTeste() throws SQLException, IOException {
        bd.fechar();
    }

    // ---- dados guardados para os testes --------------------------------------------------------------

    /** Guarda um cliente com o NIF indicado. */
    protected Cliente guardarCliente(String nome, String nif) {
        return clienteDAO.inserir(new Cliente(0, nome, nif, "910000000"));
    }

    /** Guarda um quarto ativo, sem vista, no piso certo para o número (2xx ou 3xx). */
    protected Quarto guardarQuarto(int numero, TipoQuarto tipo) {
        return quartoDAO.inserir(new Quarto(0, numero, numero / 100, "Ala poente", tipo,
                new BigDecimal("80.00"), Vista.NENHUMA, true));
    }

    /** Guarda um utilizador com palavra-passe {@code password1} (guardada só em hash). */
    protected Utilizador guardarUtilizador(String username, Perfil perfil) {
        return utilizadorDAO.inserir(Utilizador.novo(username, "password1", "Nome de " + username, perfil));
    }

    /** Guarda um fornecedor sem conta de utilizador. */
    protected Fornecedor guardarFornecedor(String identificador) {
        return fornecedorDAO.inserir(new Fornecedor(0, "Fornecedor " + identificador, identificador, "910000001"));
    }

    /**
     * Cria um artigo no stock com a quantidade indicada (diretamente na tabela, porque os artigos nascem
     * das entradas de stock) e devolve-o tal como o {@link StockDAO} o lê.
     */
    protected Artigo guardarArtigo(String nome, int quantidade) throws SQLException {
        bd.executar("INSERT INTO dbo.Artigo (Nome, Unidade, QuantidadeAtual) VALUES ('" + nome + "', 'un', "
                + quantidade + ")");
        return artigo(nome);
    }

    /** Lê do stock o artigo com este nome. */
    protected Artigo artigo(String nome) {
        return stockDAO.listarArtigos().stream().filter(a -> a.getNome().equals(nome)).findFirst().orElseThrow();
    }

    /** Compara valores monetários sem depender da escala ({@code 80} e {@code 80.00} são iguais). */
    protected static void assertValor(String esperado, BigDecimal obtido) {
        assertEquals(0, new BigDecimal(esperado).compareTo(obtido), "esperado " + esperado + ", obtido " + obtido);
    }
}
