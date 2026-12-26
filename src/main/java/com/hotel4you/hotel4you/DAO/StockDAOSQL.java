package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.DAO.db.DBConnection;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.ImportacaoFornecedor;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.StockFornecedor;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.encomenda.EncomendaFornecedor;
import com.hotel4you.hotel4you.Model.encomenda.LinhaEncomenda;
import com.hotel4you.hotel4you.Model.encomenda.TotaisEncomenda;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoMovimento;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * {@link StockDAO} sobre as tabelas {@code dbo.Fornecedor}, {@code dbo.Artigo}, {@code dbo.MovimentoStock},
 * {@code dbo.Encomenda} e {@code dbo.EncomendaLinha} (S5-04, ver {@code EsquemaDB_S5_stock_completo.sql}).
 * A quantidade usada em reservas vem da tabela {@code dbo.ReservaProduto} (S5-06).
 * <p>
 * S6-04: as saídas de stock e os consumos no check-out ficam em {@code dbo.MovimentoStock}, com a
 * justificação; a coluna {@code dbo.Artigo.Consumivel} indica os produtos que se gastam com o uso
 * (ver {@code EsquemaDB_S6_stock_saidas_equipamentos.sql}). S7-01: só as reservas com check-in contam
 * como stock em uso (o stock só baixa no check-in, não na criação da reserva).
 * <p>
 * S7-02: a coluna {@code dbo.Artigo.UnidadesPorCaixa} guarda a conversão de caixa para a unidade principal
 * (ver {@code EsquemaDB_S7_unidades_conversao.sql}).
 * <p>
 * S9-06: a tabela {@code dbo.ArtigoFornecedor} guarda a quantidade, o preço e a taxa de cada fornecedor de um
 * produto (produto mestre); S9-08: {@code dbo.MovimentoStock.IdReserva} liga os consumos e as devoluções à
 * reserva (ver {@code EsquemaDB_S9_stock_fornecedor_historico.sql}).
 */
public class StockDAOSQL implements StockDAO {

    private static final String SQL_FORNECEDOR_POR_IDENTIFICADOR =
            "SELECT IdFornecedor FROM dbo.Fornecedor WHERE Nif = ?";
    private static final String SQL_INSERIR_FORNECEDOR =
            "INSERT INTO dbo.Fornecedor (Nome, Nif, Contacto) VALUES (?, ?, ?)";
    private static final String SQL_ARTIGO_POR_NOME =
            "SELECT IdArtigo, Nome, Unidade, QuantidadeAtual FROM dbo.Artigo WHERE Nome = ?";
    private static final String SQL_INSERIR_ARTIGO =
            "INSERT INTO dbo.Artigo (Nome, Unidade, QuantidadeAtual, IdFornecedor, Consumivel) VALUES (?, ?, 0, ?, ?)";
    /** S7-02: conversão de caixa para unidades (vinda do ficheiro ou definida pelo utilizador). */
    private static final String SQL_ATUALIZAR_CONVERSAO =
            "UPDATE dbo.Artigo SET UnidadesPorCaixa = ? WHERE IdArtigo = ?";
    /** S7-02: um artigo guardado em caixas passa para unidades (só se ainda estiver em caixas). */
    private static final String SQL_CONVERTER_ARTIGO =
            "UPDATE dbo.Artigo SET QuantidadeAtual = QuantidadeAtual * ?, Unidade = 'un', UnidadesPorCaixa = ? "
                    + "WHERE IdArtigo = ? AND Unidade = 'cx'";
    /** Tabelas com quantidades do artigo que passam de caixas para unidades na conversão (S7-02). */
    private static final String[] TABELAS_COM_QUANTIDADE = {
            "QuartoProduto", "ConfigTipoQuarto_Produto", "ReservaProduto", "ServicoProduto", "MovimentoStock",
            "ArtigoFornecedor"};
    private static final String SQL_ATUALIZAR_ARTIGO =
            "UPDATE dbo.Artigo SET QuantidadeAtual = ?, IdFornecedor = ? WHERE IdArtigo = ?";
    /** Como o anterior, mas guarda também o último preço unitário, a unidade do preço e a taxa do artigo. */
    private static final String SQL_ATUALIZAR_ARTIGO_COM_PRECO =
            "UPDATE dbo.Artigo SET QuantidadeAtual = ?, IdFornecedor = ?, PrecoUnitario = ?, UnidadePreco = ?, "
                    + "TaxaPercent = ? WHERE IdArtigo = ?";
    private static final String SQL_INSERIR_ENCOMENDA =
            "INSERT INTO dbo.Encomenda (Numero, DataEncomenda, IdFornecedor, IdUtilizador, DataEntrada, Moeda, "
                    + "TotalLinhas, TotalTaxas, TotalComTaxas) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERIR_LINHA_ENCOMENDA =
            "INSERT INTO dbo.EncomendaLinha (IdEncomenda, Numero, CodigoProduto, IdArtigo, Quantidade, Unidade, "
                    + "QuantidadeCaixas, QuantidadeUnidades, PrecoUnitario, UnidadePreco, TaxaPercent, "
                    + "ValorSemTaxa, ValorTaxa, TotalLinha) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERIR_MOVIMENTO =
            "INSERT INTO dbo.MovimentoStock (IdArtigo, IdUtilizador, Tipo, Quantidade, DataHora, Justificacao, IdReserva, "
                    + "IdFornecedor, IdEncomenda) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
    /** S9-06: soma a entrada à quantidade do fornecedor neste produto (sem mexer no preço). */
    private static final String SQL_SOMAR_STOCK_FORNECEDOR =
            "UPDATE dbo.ArtigoFornecedor SET Quantidade = Quantidade + ?, UltimaEntrada = ? "
                    + "WHERE IdArtigo = ? AND IdFornecedor = ?";
    /** Como o anterior, mas guarda também o último preço e a taxa deste fornecedor. */
    private static final String SQL_SOMAR_STOCK_FORNECEDOR_COM_PRECO =
            "UPDATE dbo.ArtigoFornecedor SET Quantidade = Quantidade + ?, UltimaEntrada = ?, PrecoUnitario = ?, "
                    + "UnidadePreco = ?, TaxaPercent = ? WHERE IdArtigo = ? AND IdFornecedor = ?";
    private static final String SQL_INSERIR_STOCK_FORNECEDOR =
            "INSERT INTO dbo.ArtigoFornecedor (IdArtigo, IdFornecedor, Quantidade, UltimaEntrada, PrecoUnitario, "
                    + "UnidadePreco, TaxaPercent) VALUES (?, ?, ?, ?, ?, ?, ?)";
    /** Os fornecedores com stock do produto, da entrada mais antiga para a mais recente (o desconto sai primeiro dos mais antigos). */
    private static final String SQL_FORNECEDORES_COM_STOCK =
            "SELECT IdFornecedor, Quantidade FROM dbo.ArtigoFornecedor WHERE IdArtigo = ? AND Quantidade > 0 "
                    + "ORDER BY UltimaEntrada, IdFornecedor";
    private static final String SQL_DESCONTAR_STOCK_FORNECEDOR =
            "UPDATE dbo.ArtigoFornecedor SET Quantidade = Quantidade - ? WHERE IdArtigo = ? AND IdFornecedor = ?";
    private static final String SQL_LISTAR_STOCK_FORNECEDORES =
            "SELECT af.IdArtigo, af.Quantidade, af.PrecoUnitario, af.UnidadePreco, af.TaxaPercent, "
                    + "f.IdFornecedor, f.Nome, f.Nif, f.Contacto "
                    + "FROM dbo.ArtigoFornecedor af JOIN dbo.Fornecedor f ON f.IdFornecedor = af.IdFornecedor "
                    + "ORDER BY af.IdArtigo, f.Nome";
    /** Saída: só desconta se o stock real chegar (nunca fica negativo). */
    private static final String SQL_DESCONTAR_SAIDA =
            "UPDATE dbo.Artigo SET QuantidadeAtual = QuantidadeAtual - ? WHERE IdArtigo = ? AND QuantidadeAtual >= ?";
    /** Consumo no check-out: desconta no máximo o que existe. */
    private static final String SQL_DESCONTAR_CONSUMO =
            "UPDATE dbo.Artigo SET QuantidadeAtual = CASE WHEN QuantidadeAtual >= ? THEN QuantidadeAtual - ? ELSE 0 END "
                    + "WHERE IdArtigo = ?";
    private static final String SQL_STOCK_DO_ARTIGO =
            "SELECT Nome, QuantidadeAtual FROM dbo.Artigo WHERE IdArtigo = ?";
    /** Movimentos de stock com o artigo, o utilizador e, S9-08, a reserva e o quarto (quando há). */
    private static final String SQL_MOVIMENTOS =
            "SELECT m.Tipo, m.Quantidade, m.DataHora, m.Justificacao, m.IdReserva, q.Numero AS NumeroQuarto, "
                    + "f.Nome AS NomeFornecedor, e.Numero AS NumeroEncomenda, "
                    + "a.IdArtigo, a.Nome AS NomeArtigo, a.Unidade, a.QuantidadeAtual, a.Consumivel, "
                    + "u.IdUtilizador, u.Username, u.PasswordHash, u.Nome AS NomeUtilizador, u.Perfil, u.Ativo "
                    + "FROM dbo.MovimentoStock m "
                    + "JOIN dbo.Artigo a ON a.IdArtigo = m.IdArtigo "
                    + "JOIN dbo.Utilizador u ON u.IdUtilizador = m.IdUtilizador "
                    + "LEFT JOIN dbo.Reserva r ON r.IdReserva = m.IdReserva "
                    + "LEFT JOIN dbo.Quarto q ON q.IdQuarto = r.IdQuarto "
                    + "LEFT JOIN dbo.Fornecedor f ON f.IdFornecedor = m.IdFornecedor "
                    + "LEFT JOIN dbo.Encomenda e ON e.IdEncomenda = m.IdEncomenda ";
    private static final String SQL_LISTAR_SAIDAS = SQL_MOVIMENTOS
            + "WHERE m.Tipo IN ('SAIDA', 'UTILIZACAO') "
            + "ORDER BY m.DataHora DESC, m.IdMovimento DESC";
    /** S9-08: todos os movimentos de um só produto. */
    private static final String SQL_LISTAR_MOVIMENTOS_ARTIGO = SQL_MOVIMENTOS
            + "WHERE m.IdArtigo = ? "
            + "ORDER BY m.DataHora DESC, m.IdMovimento DESC";
    /** S10-02: entradas de um produto mestre. */
    private static final String SQL_LISTAR_ENTRADAS_ARTIGO = SQL_MOVIMENTOS
            + "WHERE m.IdArtigo = ? AND m.Tipo = 'ENTRADA' "
            + "ORDER BY m.DataHora, m.IdMovimento";
    /** S10-02: saídas e consumos de um produto mestre. */
    private static final String SQL_LISTAR_SAIDAS_ARTIGO = SQL_MOVIMENTOS
            + "WHERE m.IdArtigo = ? AND m.Tipo IN ('SAIDA', 'UTILIZACAO') "
            + "ORDER BY m.DataHora DESC, m.IdMovimento DESC";
    /**
     * Quantidade do artigo {@code a} em uso nas reservas com check-in (S7-01): o stock só baixa no
     * check-in, por isso as pendentes ainda não usam stock; as canceladas e as que já fizeram
     * check-out deixaram de o usar.
     * Também é usada pelo {@link ReservaDAOSQL} para confirmar o stock ao guardar uma reserva.
     */
    static final String SQL_USADO_EM_RESERVAS =
            "(SELECT ISNULL(SUM(rp.Quantidade), 0) FROM dbo.ReservaProduto rp "
                    + "JOIN dbo.Reserva r ON r.IdReserva = rp.IdReserva "
                    + "WHERE rp.IdArtigo = a.IdArtigo AND r.Estado = 'CHECK_IN')";
    /** Artigo com o fornecedor (JOIN) e o que está em uso nas reservas, numa só consulta (S9-01). */
    private static final String SQL_SELECT_ARTIGOS =
            "SELECT a.IdArtigo, a.Nome, a.Unidade, a.QuantidadeAtual, a.Consumivel, a.UnidadesPorCaixa, "
                    + SQL_USADO_EM_RESERVAS + " AS UsadoEmReservas, "
                    + "a.PrecoUnitario, a.UnidadePreco, a.TaxaPercent, "
                    + "f.IdFornecedor, f.Nome AS NomeFornecedor, f.Nif, f.Contacto "
                    + "FROM dbo.Artigo a LEFT JOIN dbo.Fornecedor f ON f.IdFornecedor = a.IdFornecedor ";
    private static final String SQL_LISTAR_ARTIGOS = SQL_SELECT_ARTIGOS + "ORDER BY a.Nome";
    /** S9-01: só os artigos com stock disponível; o filtro é feito no WHERE. */
    private static final String SQL_LISTAR_DISPONIVEIS = SQL_SELECT_ARTIGOS
            + "WHERE a.QuantidadeAtual - " + SQL_USADO_EM_RESERVAS + " > 0 ORDER BY a.Nome";
    private static final String SQL_ARTIGO_POR_ID = SQL_SELECT_ARTIGOS + "WHERE a.IdArtigo = ?";

    @Override
    public void registarEntrada(Fornecedor fornecedor, EncomendaFornecedor encomenda,
                                List<MovimentoStock> entradas) {
        exigirUmaEntradaPorLinha(encomenda, entradas);
        // S9-04: o cabeçalho da encomenda e as linhas (movimentos) ficam todos ou nenhum.
        SqlUtil.emTransacao("Não foi possível registar a entrada de stock.", conn -> {
            gravarEntrada(conn, fornecedor, encomenda, entradas);
            return null;
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * S9-04: a entrada em stock (cabeçalho e linhas da encomenda) e a aprovação do ficheiro ficam na mesma
     * transação. Se o ficheiro já tiver sido aprovado ou rejeitado por outro utilizador, é feito rollback e
     * o material não dá entrada duas vezes.
     */
    @Override
    public void registarEntradaAprovada(Fornecedor fornecedor, EncomendaFornecedor encomenda,
                                        List<MovimentoStock> entradas, ImportacaoFornecedor aprovada,
                                        ImportacaoDAO importacaoDAO) {
        exigirUmaEntradaPorLinha(encomenda, entradas);
        SqlUtil.emTransacao("Não foi possível aprovar o ficheiro e dar entrada em stock.", conn -> {
            gravarEntrada(conn, fornecedor, encomenda, entradas);
            ImportacaoDAOSQL.guardarDecisao(conn, aprovada);
            return null;
        });
    }

    private static void exigirUmaEntradaPorLinha(EncomendaFornecedor encomenda, List<MovimentoStock> entradas) {
        if (encomenda != null && encomenda.linhas().size() != entradas.size()) {
            throw new IllegalArgumentException("Tem de haver uma entrada por cada linha da encomenda.");
        }
    }

    /** Fornecedor, cabeçalho da encomenda e uma linha (movimento) por entrada; sem commit. */
    private static void gravarEntrada(Connection conn, Fornecedor fornecedor, EncomendaFornecedor encomenda,
                                      List<MovimentoStock> entradas) throws SQLException {
        guardarFornecedor(conn, fornecedor);
        int idEncomenda = encomenda == null || entradas.isEmpty() ? 0
                : guardarEncomenda(conn, fornecedor, encomenda, entradas.get(0));
        String origem = descreverOrigem(fornecedor, encomenda);
        for (int i = 0; i < entradas.size(); i++) {
            LinhaEncomenda linha = encomenda == null ? null : encomenda.linhas().get(i);
            registarMovimento(conn, fornecedor, entradas.get(i), idEncomenda, linha, origem);
        }
    }

    @Override
    public List<Artigo> listarArtigos() {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_LISTAR_ARTIGOS);
             ResultSet rs = ps.executeQuery()) {
            List<Artigo> artigos = new ArrayList<>();
            while (rs.next()) {
                artigos.add(mapearArtigo(rs));
            }
            carregarStockPorFornecedor(conn, artigos);   // S9-06
            return artigos;
        } catch (SQLException e) {
            throw new DAOException("Não foi possível consultar o stock.", e);
        }
    }

    @Override
    public List<Artigo> listarArtigosDisponiveis() {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_LISTAR_DISPONIVEIS);
             ResultSet rs = ps.executeQuery()) {
            List<Artigo> artigos = new ArrayList<>();
            while (rs.next()) {
                artigos.add(mapearArtigo(rs));
            }
            carregarStockPorFornecedor(conn, artigos);   // S9-06
            return artigos;
        } catch (SQLException e) {
            throw new DAOException("Não foi possível consultar o stock disponível.", e);
        }
    }

    @Override
    public Optional<Artigo> procurarArtigo(int id) {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_ARTIGO_POR_ID)) {
            ps.setInt(1, id);
            List<Artigo> encontrado = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    encontrado.add(mapearArtigo(rs));
                }
            }
            carregarStockPorFornecedor(conn, encontrado);   // S9-06
            return encontrado.stream().findFirst();
        } catch (SQLException e) {
            throw new DAOException("Não foi possível consultar o artigo.", e);
        }
    }

    @Override
    public void registarSaidas(List<MovimentoStock> saidas) {
        exigirSaidas(saidas);
        if (saidas.isEmpty()) {
            return;
        }
        SqlUtil.emTransacao("Não foi possível registar a saída de stock.", conn -> {
            registarSaidas(conn, saidas);
            return null;
        });
    }

    /**
     * Regista saídas de stock com a ligação {@code conn}, dentro da transação de quem chama (ex.: o
     * check-out, S9-04, e o cancelamento de uma reserva). Não faz commit.
     *
     * @throws DAOException se o stock real não chegar para uma saída
     */
    static void registarSaidas(Connection conn, List<MovimentoStock> saidas) throws SQLException {
        exigirSaidas(saidas);
        for (MovimentoStock saida : saidas) {
            descontar(conn, saida);
            inserirMovimento(conn, saida.getArtigo().getId(), saida, saida.getJustificacao(), null, null);
        }
    }

    private static void exigirSaidas(List<MovimentoStock> saidas) {
        for (MovimentoStock saida : saidas) {
            if (saida.getTipo() == TipoMovimento.ENTRADA) {
                throw new IllegalArgumentException("As entradas registam-se com registarEntrada.");
            }
        }
    }

    @Override
    public List<MovimentoStock> listarSaidas() {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_LISTAR_SAIDAS);
             ResultSet rs = ps.executeQuery()) {
            List<MovimentoStock> saidas = new ArrayList<>();
            while (rs.next()) {
                saidas.add(mapearMovimento(rs));
            }
            return saidas;
        } catch (SQLException e) {
            throw new DAOException("Não foi possível consultar o histórico de saídas.", e);
        }
    }

    @Override
    public List<MovimentoStock> listarMovimentos(int idArtigo) {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_LISTAR_MOVIMENTOS_ARTIGO)) {
            ps.setInt(1, idArtigo);
            try (ResultSet rs = ps.executeQuery()) {
                List<MovimentoStock> movimentos = new ArrayList<>();
                while (rs.next()) {
                    movimentos.add(mapearMovimento(rs));
                }
                return movimentos;
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível consultar o histórico de movimentos do produto.", e);
        }
    }

    @Override
    public List<MovimentoStock> listarEntradas(int idArtigo) {
        return listarDoArtigo(SQL_LISTAR_ENTRADAS_ARTIGO, idArtigo);
    }

    @Override
    public List<MovimentoStock> listarSaidas(int idArtigo) {
        return listarDoArtigo(SQL_LISTAR_SAIDAS_ARTIGO, idArtigo);
    }

    private List<MovimentoStock> listarDoArtigo(String sql, int idArtigo) {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idArtigo);
            try (ResultSet rs = ps.executeQuery()) {
                List<MovimentoStock> movimentos = new ArrayList<>();
                while (rs.next()) {
                    movimentos.add(mapearMovimento(rs));
                }
                return movimentos;
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível consultar o histórico do produto.", e);
        }
    }

    @Override
    public void definirConsumivel(int idArtigo, boolean consumivel) {
        try (Connection conn = DBConnection.getConnection()) {
            int linhas = SqlUtil.executar(conn, "UPDATE dbo.Artigo SET Consumivel = ? WHERE IdArtigo = ?", ps -> {
                ps.setBoolean(1, consumivel);
                ps.setInt(2, idArtigo);
            });
            if (linhas == 0) {
                throw new DAOException("O artigo com id " + idArtigo + " não existe.");
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível guardar o artigo.", e);
        }
    }

    @Override
    public void guardarConversaoCaixa(int idArtigo, int unidadesPorCaixa, boolean converterCaixas) {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int linhas;
                if (converterCaixas) {
                    linhas = SqlUtil.executar(conn, SQL_CONVERTER_ARTIGO, ps -> {
                        ps.setInt(1, unidadesPorCaixa);
                        ps.setInt(2, unidadesPorCaixa);
                        ps.setInt(3, idArtigo);
                    });
                    if (linhas == 1) {
                        for (String tabela : TABELAS_COM_QUANTIDADE) {
                            SqlUtil.executar(conn, "UPDATE dbo." + tabela + " SET Quantidade = Quantidade * ? "
                                    + "WHERE IdArtigo = ?", ps -> {
                                ps.setInt(1, unidadesPorCaixa);
                                ps.setInt(2, idArtigo);
                            });
                        }
                    }
                } else {
                    linhas = SqlUtil.executar(conn, SQL_ATUALIZAR_CONVERSAO, ps -> {
                        ps.setInt(1, unidadesPorCaixa);
                        ps.setInt(2, idArtigo);
                    });
                }
                if (linhas == 0) {
                    conn.rollback();
                    throw new DAOException("O artigo com id " + idArtigo + " não existe ou já não está em caixas.");
                }
                conn.commit();
            } catch (SQLException e) {
                SqlUtil.reverter(conn, e);
                throw new DAOException("Não foi possível guardar a conversão do artigo.", e);
            } catch (RuntimeException e) {
                SqlUtil.reverter(conn, e);   // S9-04: ex.: regra que falhou a meio; nada fica gravado
                throw e;
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível guardar a conversão do artigo.", e);
        }
    }

    /** Desconta a saída ou o consumo ao stock real; uma saída sem stock suficiente lança DAOException. */
    private static void descontar(Connection conn, MovimentoStock saida) throws SQLException {
        if (!saida.getTipo().alteraStock()) {
            return;   // S9-08: a devolução só fica no histórico
        }
        int id = saida.getArtigo().getId();
        int quantidade = saida.getQuantidade();
        int linhas;
        if (saida.getTipo() == TipoMovimento.SAIDA) {
            linhas = SqlUtil.executar(conn, SQL_DESCONTAR_SAIDA, ps -> {
                ps.setInt(1, quantidade);
                ps.setInt(2, id);
                ps.setInt(3, quantidade);
            });
        } else {
            linhas = SqlUtil.executar(conn, SQL_DESCONTAR_CONSUMO, ps -> {
                ps.setInt(1, quantidade);
                ps.setInt(2, quantidade);
                ps.setInt(3, id);
            });
        }
        if (linhas == 1) {
            descontarFornecedores(conn, id, quantidade);
            return;
        }
        try (PreparedStatement ps = conn.prepareStatement(SQL_STOCK_DO_ARTIGO)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new DAOException("O artigo '" + saida.getArtigo().getNome() + "' já não existe.");
                }
                throw new DAOException("Stock insuficiente de '" + rs.getString("Nome") + "': existem "
                        + rs.getInt("QuantidadeAtual") + " e foram pedidos " + quantidade + ".");
            }
        }
    }

    private static void inserirMovimento(Connection conn, int idArtigo, MovimentoStock movimento,
                                         String justificacao, Integer idFornecedor,
                                         Integer idEncomenda) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SQL_INSERIR_MOVIMENTO)) {
            ps.setInt(1, idArtigo);
            ps.setInt(2, movimento.getUtilizador().getId());
            ps.setString(3, movimento.getTipo().name());
            ps.setInt(4, movimento.getQuantidade());
            SqlUtil.definirDataHora(ps, 5, movimento.getDataHora());
            ps.setString(6, justificacao);
            definirInteiroOuNulo(ps, 7, movimento.getIdReserva());
            definirInteiroOuNulo(ps, 8, idFornecedor);
            definirInteiroOuNulo(ps, 9, idEncomenda);
            ps.executeUpdate();
        }
    }

    private static void guardarFornecedor(Connection conn, Fornecedor fornecedor) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SQL_FORNECEDOR_POR_IDENTIFICADOR)) {
            ps.setString(1, fornecedor.getIdentificador());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    fornecedor.setId(rs.getInt("IdFornecedor"));
                    return;
                }
            }
        }
        int id = SqlUtil.inserirComId(conn, SQL_INSERIR_FORNECEDOR, ps -> {
            ps.setString(1, fornecedor.getNome());
            ps.setString(2, fornecedor.getIdentificador());
            ps.setString(3, fornecedor.getContacto());
        });
        fornecedor.setId(id);
    }

    /** Guarda o cabeçalho da encomenda com os totais calculados; a data/hora de entrada é a da primeira entrada. */
    private static int guardarEncomenda(Connection conn, Fornecedor fornecedor, EncomendaFornecedor encomenda,
                                        MovimentoStock primeiraEntrada) throws SQLException {
        TotaisEncomenda totais = encomenda.totais();
        return SqlUtil.inserirComId(conn, SQL_INSERIR_ENCOMENDA, ps -> {
            ps.setString(1, encomenda.numero());
            ps.setDate(2, java.sql.Date.valueOf(encomenda.data()));
            ps.setInt(3, fornecedor.getId());
            ps.setInt(4, primeiraEntrada.getUtilizador().getId());
            SqlUtil.definirDataHora(ps, 5, primeiraEntrada.getDataHora());
            ps.setString(6, totais.moeda());
            ps.setBigDecimal(7, totais.totalLinhas());
            ps.setBigDecimal(8, totais.totalTaxas());
            ps.setBigDecimal(9, totais.totalComTaxas());
        });
    }

    /**
     * Soma a entrada ao artigo (criado se não existir) e regista o movimento. Se vier a linha da encomenda,
     * guarda o preço e a taxa no artigo e a linha em {@code dbo.EncomendaLinha}.
     */
    private static void registarMovimento(Connection conn, Fornecedor fornecedor, MovimentoStock entrada,
                                          int idEncomenda, LinhaEncomenda linha, String origem) throws SQLException {
        Artigo pedido = entrada.getArtigo();
        Artigo guardado = procurarArtigo(conn, pedido.getNome()).orElse(null);
        if (guardado == null) {
            int id = SqlUtil.inserirComId(conn, SQL_INSERIR_ARTIGO, ps -> {
                ps.setString(1, pedido.getNome());
                ps.setString(2, pedido.getUnidade());
                ps.setInt(3, fornecedor.getId());
                ps.setBoolean(4, pedido.isConsumivel());   // S8-05: indicado na criação do produto
            });
            guardado = new Artigo(id, pedido.getNome(), pedido.getUnidade(), 0);
            guardado.setConsumivel(pedido.isConsumivel());
        }
        guardado.aplicar(entrada);
        final Artigo atualizado = guardado;
        if (linha == null) {
            SqlUtil.executar(conn, SQL_ATUALIZAR_ARTIGO, ps -> {
                ps.setInt(1, atualizado.getQuantidadeAtual());
                ps.setInt(2, fornecedor.getId());
                ps.setInt(3, atualizado.getId());
            });
        } else {
            SqlUtil.executar(conn, SQL_ATUALIZAR_ARTIGO_COM_PRECO, ps -> {
                ps.setInt(1, atualizado.getQuantidadeAtual());
                ps.setInt(2, fornecedor.getId());
                ps.setBigDecimal(3, linha.precoUnitario().preco().valor());
                ps.setString(4, linha.precoUnitario().unidade().getAbreviatura());
                ps.setInt(5, linha.imposto().percentagem());
                ps.setInt(6, atualizado.getId());
            });
        }
        if (pedido.temConversaoCaixa()) {   // S7-02: guarda a conversão do ficheiro ou a definida na aprovação
            SqlUtil.executar(conn, SQL_ATUALIZAR_CONVERSAO, ps -> {
                ps.setInt(1, pedido.getUnidadesPorCaixa());
                ps.setInt(2, atualizado.getId());
            });
        }
        registarStockDoFornecedor(conn, fornecedor, atualizado.getId(), entrada, linha);   // S9-06
        Integer encomendaDaEntrada = null;
        if (idEncomenda > 0) {
            encomendaDaEntrada = idEncomenda;
        }
        inserirMovimento(conn, atualizado.getId(), entrada, origem, fornecedor.getId(), encomendaDaEntrada);
        if (linha != null) {
            guardarLinha(conn, idEncomenda, atualizado.getId(), pedido.getUnidade(), entrada.getQuantidade(), linha);
        }
        pedido.setId(atualizado.getId());
    }

    /** Texto da entrada no histórico do produto (S9-08), por exemplo "Encomenda 123 - Fornecedor A". */
    private static String descreverOrigem(Fornecedor fornecedor, EncomendaFornecedor encomenda) {
        String texto = encomenda == null ? "Entrada de " + fornecedor.getNome()
                : "Encomenda " + encomenda.numero() + " - " + fornecedor.getNome();
        return texto.length() > MovimentoStock.MAX_JUSTIFICACAO
                ? texto.substring(0, MovimentoStock.MAX_JUSTIFICACAO) : texto;
    }

    /**
     * S9-06: soma a entrada à quantidade que este fornecedor tem do produto (criando a linha do fornecedor se for
     * a primeira vez). Outros fornecedores do mesmo produto não são tocados, por isso a origem do stock não se perde.
     */
    private static void registarStockDoFornecedor(Connection conn, Fornecedor fornecedor, int idArtigo,
                                                  MovimentoStock entrada, LinhaEncomenda linha) throws SQLException {
        int quantidade = entrada.getQuantidade();
        int atualizadas;
        if (linha == null) {
            atualizadas = SqlUtil.executar(conn, SQL_SOMAR_STOCK_FORNECEDOR, ps -> {
                ps.setInt(1, quantidade);
                SqlUtil.definirDataHora(ps, 2, entrada.getDataHora());
                ps.setInt(3, idArtigo);
                ps.setInt(4, fornecedor.getId());
            });
        } else {
            atualizadas = SqlUtil.executar(conn, SQL_SOMAR_STOCK_FORNECEDOR_COM_PRECO, ps -> {
                ps.setInt(1, quantidade);
                SqlUtil.definirDataHora(ps, 2, entrada.getDataHora());
                ps.setBigDecimal(3, linha.precoUnitario().preco().valor());
                ps.setString(4, linha.precoUnitario().unidade().getAbreviatura());
                ps.setInt(5, linha.imposto().percentagem());
                ps.setInt(6, idArtigo);
                ps.setInt(7, fornecedor.getId());
            });
        }
        if (atualizadas > 0) {
            return;
        }
        SqlUtil.executar(conn, SQL_INSERIR_STOCK_FORNECEDOR, ps -> {
            ps.setInt(1, idArtigo);
            ps.setInt(2, fornecedor.getId());
            ps.setInt(3, quantidade);
            SqlUtil.definirDataHora(ps, 4, entrada.getDataHora());
            if (linha == null) {
                ps.setNull(5, Types.DECIMAL);
                ps.setNull(6, Types.NVARCHAR);
                ps.setNull(7, Types.TINYINT);
            } else {
                ps.setBigDecimal(5, linha.precoUnitario().preco().valor());
                ps.setString(6, linha.precoUnitario().unidade().getAbreviatura());
                ps.setInt(7, linha.imposto().percentagem());
            }
        });
    }

    /**
     * S9-06: uma saída ou um consumo desconta o stock aos fornecedores do produto, primeiro aos que têm a entrada
     * mais antiga. O que não estiver atribuído a nenhum fornecedor (stock antigo sem fornecedor) não desconta a ninguém.
     */
    private static void descontarFornecedores(Connection conn, int idArtigo, int quantidade) throws SQLException {
        List<int[]> fornecedores = new ArrayList<>();   // {idFornecedor, quantidade}
        try (PreparedStatement ps = conn.prepareStatement(SQL_FORNECEDORES_COM_STOCK)) {
            ps.setInt(1, idArtigo);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    fornecedores.add(new int[]{rs.getInt("IdFornecedor"), rs.getInt("Quantidade")});
                }
            }
        }
        int porDescontar = quantidade;
        for (int[] fornecedor : fornecedores) {
            if (porDescontar <= 0) {
                return;
            }
            int descontar = Math.min(porDescontar, fornecedor[1]);
            SqlUtil.executar(conn, SQL_DESCONTAR_STOCK_FORNECEDOR, ps -> {
                ps.setInt(1, descontar);
                ps.setInt(2, idArtigo);
                ps.setInt(3, fornecedor[0]);
            });
            porDescontar -= descontar;
        }
    }

    /** S9-06: junta a cada artigo a quantidade, o preço e a taxa de cada fornecedor. */
    private static void carregarStockPorFornecedor(Connection conn, List<Artigo> artigos) throws SQLException {
        Map<Integer, List<StockFornecedor>> porArtigo = new LinkedHashMap<>();
        try (PreparedStatement ps = conn.prepareStatement(SQL_LISTAR_STOCK_FORNECEDORES);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Fornecedor fornecedor = new Fornecedor(rs.getInt("IdFornecedor"), rs.getString("Nome"),
                        rs.getString("Nif"), rs.getString("Contacto"));
                BigDecimal preco = rs.getBigDecimal("PrecoUnitario");
                int taxa = rs.getInt("TaxaPercent");
                boolean semTaxa = rs.wasNull();
                porArtigo.computeIfAbsent(rs.getInt("IdArtigo"), id -> new ArrayList<>())
                        .add(new StockFornecedor(fornecedor, rs.getInt("Quantidade"), preco,
                                rs.getString("UnidadePreco"), semTaxa ? null : taxa));
            }
        }
        for (Artigo artigo : artigos) {
            artigo.setStockPorFornecedor(porArtigo.get(artigo.getId()));
        }
    }

    /** Lê um movimento das consultas {@link #SQL_MOVIMENTOS}, com a reserva e o quarto quando existem (S9-08). */
    private static MovimentoStock mapearMovimento(ResultSet rs) throws SQLException {
        Artigo artigo = new Artigo(rs.getInt("IdArtigo"), rs.getString("NomeArtigo"),
                rs.getString("Unidade"), rs.getInt("QuantidadeAtual"));
        artigo.setConsumivel(rs.getBoolean("Consumivel"));
        Utilizador utilizador = new Utilizador(rs.getInt("IdUtilizador"), rs.getString("Username"),
                rs.getString("PasswordHash"), rs.getString("NomeUtilizador"),
                Perfil.valueOf(rs.getString("Perfil")), rs.getBoolean("Ativo"));
        int idReserva = rs.getInt("IdReserva");
        boolean semReserva = rs.wasNull();
        int numeroQuarto = rs.getInt("NumeroQuarto");
        boolean semQuarto = rs.wasNull();
        MovimentoStock movimento = new MovimentoStock(TipoMovimento.valueOf(rs.getString("Tipo").trim()),
                rs.getInt("Quantidade"), SqlUtil.lerDataHora(rs, "DataHora"), utilizador, artigo,
                rs.getString("Justificacao"), semReserva ? null : idReserva, semQuarto ? null : numeroQuarto);
        movimento.definirOrigem(rs.getString("NomeFornecedor"), rs.getString("NumeroEncomenda"));
        return movimento;
    }

    /** Guarda a linha da encomenda com os valores calculados (valor sem taxa, taxa e total da linha). */
    private static void guardarLinha(Connection conn, int idEncomenda, int idArtigo, String unidade, int quantidade,
                                     LinhaEncomenda linha) throws SQLException {
        SqlUtil.executar(conn, SQL_INSERIR_LINHA_ENCOMENDA, ps -> {
            ps.setInt(1, idEncomenda);
            ps.setInt(2, linha.numero());
            ps.setString(3, linha.codigoProduto());
            ps.setInt(4, idArtigo);
            ps.setInt(5, quantidade);
            ps.setString(6, unidade);
            definirInteiroOuNulo(ps, 7, linha.caixas().isPresent() ? linha.caixas().getAsInt() : null);
            definirInteiroOuNulo(ps, 8, linha.unidades().isPresent() ? linha.unidades().getAsInt() : null);
            ps.setBigDecimal(9, linha.precoUnitario().preco().valor());
            ps.setString(10, linha.precoUnitario().unidade().getAbreviatura());
            ps.setInt(11, linha.imposto().percentagem());
            ps.setBigDecimal(12, linha.subtotalCalculado());
            ps.setBigDecimal(13, linha.taxaCalculada());
            ps.setBigDecimal(14, linha.totalCalculado());
        });
    }

    private static void definirInteiroOuNulo(PreparedStatement ps, int indice, Integer valor)
            throws SQLException {
        if (valor == null) {
            ps.setNull(indice, Types.INTEGER);
        } else {
            ps.setInt(indice, valor);
        }
    }

    private static Optional<Artigo> procurarArtigo(Connection conn, String nome) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SQL_ARTIGO_POR_NOME)) {
            ps.setString(1, nome);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(new Artigo(rs.getInt("IdArtigo"), rs.getString("Nome"),
                        rs.getString("Unidade"), rs.getInt("QuantidadeAtual")));
            }
        }
    }

    private static Artigo mapearArtigo(ResultSet rs) throws SQLException {
        Artigo artigo = new Artigo(rs.getInt("IdArtigo"), rs.getString("Nome"),
                rs.getString("Unidade"), rs.getInt("QuantidadeAtual"));
        artigo.setQuantidadeReservada(rs.getInt("UsadoEmReservas"));
        artigo.setConsumivel(rs.getBoolean("Consumivel"));
        int unidadesPorCaixa = rs.getInt("UnidadesPorCaixa");
        if (!rs.wasNull()) {
            artigo.definirConversaoCaixa(unidadesPorCaixa);
        }
        BigDecimal preco = rs.getBigDecimal("PrecoUnitario");
        int taxa = rs.getInt("TaxaPercent");
        boolean semTaxa = rs.wasNull();
        if (preco != null) {
            artigo.setUltimoPreco(preco, rs.getString("UnidadePreco"), semTaxa ? null : taxa);
        }
        int idFornecedor = rs.getInt("IdFornecedor");
        if (!rs.wasNull()) {
            artigo.setFornecedor(new Fornecedor(idFornecedor, rs.getString("NomeFornecedor"),
                    rs.getString("Nif"), rs.getString("Contacto")));
        }
        return artigo;
    }
}
