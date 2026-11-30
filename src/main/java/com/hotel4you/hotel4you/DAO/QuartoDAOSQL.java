package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.DAO.db.DBConnection;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Equipamento;
import com.hotel4you.hotel4you.Model.ProdutoQuarto;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.Vista;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * {@link QuartoDAO} sobre as tabelas {@code dbo.Quarto} e {@code dbo.Quarto_Equipamento}.
 * Gravar um quarto e a sua lista de equipamentos é feito numa só transação.
 * <p>
 * S6-05: os equipamentos escolhidos a partir do stock ficam na tabela de ligação {@code dbo.QuartoProduto}
 * (quarto, produto do stock e quantidade), gravada na mesma transação do quarto.
 * <p>
 * S6-09: guarda também se o preço e os equipamentos do quarto são exceções à configuração do seu tipo.
 */
public class QuartoDAOSQL implements QuartoDAO {

    /** Quarto com o valor da vista em vigor (tabela dbo.SuplementoVista, editável pelo gestor). */
    private static final String SELECT = "SELECT q.IdQuarto, q.Numero, q.Piso, q.Local, q.Tipo, q.PrecoBase, q.Vista, "
            + "q.Ativo, q.PrecoPersonalizado, q.EquipamentosPersonalizados, sv.Valor AS SuplementoVista "
            + "FROM dbo.Quarto q "
            + "LEFT JOIN dbo.SuplementoVista sv ON sv.Vista = q.Vista";

    @Override
    public Quarto inserir(Quarto quarto) {
        String sql = "INSERT INTO dbo.Quarto (Numero, Piso, Local, Tipo, PrecoBase, Vista, Ativo, PrecoPersonalizado, "
                + "EquipamentosPersonalizados) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        Set<Integer> equipamentos = idsDosEquipamentos(quarto);
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int id = SqlUtil.inserirComId(conn, sql, ps -> {
                    ps.setInt(1, quarto.getNumero());
                    ps.setInt(2, quarto.getPiso());
                    ps.setString(3, quarto.getLocal());
                    ps.setString(4, quarto.getTipo().name());
                    ps.setBigDecimal(5, quarto.getPrecoBase());
                    ps.setString(6, quarto.getVista().name());
                    ps.setBoolean(7, quarto.isAtivo());
                    ps.setBoolean(8, quarto.isPrecoPersonalizado());
                    ps.setBoolean(9, quarto.isEquipamentosPersonalizados());
                });
                gravarEquipamentos(conn, id, equipamentos);
                gravarProdutos(conn, id, quarto.getProdutos());
                conn.commit();
                quarto.setId(id);
                return quarto;
            } catch (SQLException e) {
                SqlUtil.reverter(conn, e);
                if (SqlUtil.violaUnicidade(e)) {
                    throw new DAOException("Já existe o quarto número " + quarto.getNumero() + ".", e);
                }
                throw new DAOException("Não foi possível guardar o quarto.", e);
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível guardar o quarto.", e);
        }
    }

    @Override
    public void atualizar(Quarto quarto) {
        String sql = "UPDATE dbo.Quarto SET Local = ?, Tipo = ?, PrecoBase = ?, Vista = ?, Ativo = ?, "
                + "PrecoPersonalizado = ?, EquipamentosPersonalizados = ? WHERE IdQuarto = ?";
        Set<Integer> equipamentos = idsDosEquipamentos(quarto);
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int linhas = SqlUtil.executar(conn, sql, ps -> {
                    ps.setString(1, quarto.getLocal());
                    ps.setString(2, quarto.getTipo().name());
                    ps.setBigDecimal(3, quarto.getPrecoBase());
                    ps.setString(4, quarto.getVista().name());
                    ps.setBoolean(5, quarto.isAtivo());
                    ps.setBoolean(6, quarto.isPrecoPersonalizado());
                    ps.setBoolean(7, quarto.isEquipamentosPersonalizados());
                    ps.setInt(8, quarto.getId());
                });
                if (linhas == 0) {
                    conn.rollback();
                    throw new DAOException("O quarto com id " + quarto.getId() + " não existe.");
                }
                SqlUtil.executar(conn, "DELETE FROM dbo.Quarto_Equipamento WHERE IdQuarto = ?",
                        ps -> ps.setInt(1, quarto.getId()));
                gravarEquipamentos(conn, quarto.getId(), equipamentos);
                SqlUtil.executar(conn, "DELETE FROM dbo.QuartoProduto WHERE IdQuarto = ?",
                        ps -> ps.setInt(1, quarto.getId()));
                gravarProdutos(conn, quarto.getId(), quarto.getProdutos());
                conn.commit();
            } catch (SQLException e) {
                SqlUtil.reverter(conn, e);
                throw new DAOException("Não foi possível atualizar o quarto.", e);
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível atualizar o quarto.", e);
        }
    }

    @Override
    public void remover(int id) {
        try (Connection conn = DBConnection.getConnection()) {
            int linhas = SqlUtil.executar(conn, "DELETE FROM dbo.Quarto WHERE IdQuarto = ?", ps -> ps.setInt(1, id));
            if (linhas == 0) {
                throw new DAOException("O quarto com id " + id + " não existe.");
            }
        } catch (SQLException e) {
            if (SqlUtil.violaChaveEstrangeira(e)) {
                throw new DAOException("O quarto tem reservas associadas e não pode ser removido; desative-o.", e);
            }
            throw new DAOException("Não foi possível remover o quarto.", e);
        }
    }

    @Override
    public Optional<Quarto> procurarPorId(int id) {
        return procurarUm(SELECT + " WHERE q.IdQuarto = ?", ps -> ps.setInt(1, id));
    }

    @Override
    public Optional<Quarto> procurarPorNumero(int numero) {
        return procurarUm(SELECT + " WHERE q.Numero = ?", ps -> ps.setInt(1, numero));
    }

    @Override
    public List<Quarto> listarTodos() {
        return listar(SELECT + " ORDER BY q.Numero", ps -> { });
    }

    @Override
    public List<Quarto> listarAtivos() {
        return listar(SELECT + " WHERE q.Ativo = 1 ORDER BY q.Numero", ps -> { });
    }

    @Override
    public List<Quarto> listarDisponiveis(TipoQuarto tipo, LocalDate dataEntrada, LocalDate dataSaida) {
        if (dataEntrada == null || dataSaida == null || !dataSaida.isAfter(dataEntrada)) {
            throw new IllegalArgumentException("A data de saída deve ser posterior à de entrada.");
        }
        String sql = SELECT + " WHERE q.Ativo = 1"
                + (tipo == null ? "" : " AND q.Tipo = ?")
                + " AND NOT EXISTS (SELECT 1 FROM dbo.Reserva r WHERE r.IdQuarto = q.IdQuarto"
                + " AND r.Estado IN ('PENDENTE', 'CHECK_IN') AND r.DataEntrada < ? AND r.DataSaida > ?)"
                + " ORDER BY q.Numero";
        return listar(sql, ps -> {
            int i = 1;
            if (tipo != null) {
                ps.setString(i++, tipo.name());
            }
            ps.setDate(i++, Date.valueOf(dataSaida));
            ps.setDate(i, Date.valueOf(dataEntrada));
        });
    }

    private Optional<Quarto> procurarUm(String sql, SqlUtil.Preparador p) {
        List<Quarto> encontrados = listar(sql, p);
        return encontrados.isEmpty() ? Optional.empty() : Optional.of(encontrados.get(0));
    }

    /** Lê vários quartos de uma vez (com equipamentos e produtos), com a ligação {@code conn} (S7-05). */
    static Map<Integer, Quarto> lerPorIds(Connection conn, Collection<Integer> ids) throws SQLException {
        Map<Integer, Quarto> lidos = new HashMap<>();
        SqlUtil.emLotes(ids, (lote, marcas) -> {
            for (Quarto quarto : listar(conn, SELECT + " WHERE q.IdQuarto IN (" + marcas + ")",
                    ps -> SqlUtil.preencherIds(ps, 1, lote))) {
                lidos.put(quarto.getId(), quarto);
            }
        });
        return lidos;
    }

    private List<Quarto> listar(String sql, SqlUtil.Preparador p) {
        try (Connection conn = DBConnection.getConnection()) {
            return listar(conn, sql, p);
        } catch (SQLException e) {
            throw new DAOException("Não foi possível consultar os quartos.", e);
        }
    }

    private static List<Quarto> listar(Connection conn, String sql, SqlUtil.Preparador p) throws SQLException {
        List<Quarto> lista = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            p.preparar(ps);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapear(rs));
                }
            }
        }
        // S7-05: os equipamentos e os produtos de todos os quartos são lidos de uma vez (2 consultas),
        // em vez de 2 consultas por quarto.
        Map<Integer, Quarto> porId = new HashMap<>();
        for (Quarto quarto : lista) {
            porId.put(quarto.getId(), quarto);
        }
        carregarEquipamentos(conn, porId);
        carregarProdutos(conn, porId);
        return lista;
    }

    private static Quarto mapear(ResultSet rs) throws SQLException {
        Quarto quarto = new Quarto(rs.getInt("IdQuarto"), rs.getInt("Numero"), rs.getInt("Piso"), rs.getString("Local"),
                TipoQuarto.valueOf(rs.getString("Tipo")), rs.getBigDecimal("PrecoBase"),
                Vista.valueOf(rs.getString("Vista")), rs.getBoolean("Ativo"));
        quarto.setPrecoPersonalizado(rs.getBoolean("PrecoPersonalizado"));
        quarto.setEquipamentosPersonalizados(rs.getBoolean("EquipamentosPersonalizados"));
        BigDecimal suplemento = rs.getBigDecimal("SuplementoVista");
        if (suplemento != null) {
            quarto.setSuplementoVista(suplemento);
        }
        return quarto;
    }

    /** Lê os equipamentos de todos os quartos de {@code quartos} (por id) de uma vez. */
    private static void carregarEquipamentos(Connection conn, Map<Integer, Quarto> quartos) throws SQLException {
        SqlUtil.emLotes(quartos.keySet(), (lote, marcas) -> {
            String sql = "SELECT qe.IdQuarto, e.IdEquipamento, e.Nome FROM dbo.Quarto_Equipamento qe "
                    + "JOIN dbo.Equipamento e ON e.IdEquipamento = qe.IdEquipamento "
                    + "WHERE qe.IdQuarto IN (" + marcas + ") ORDER BY qe.IdQuarto, e.Nome";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                SqlUtil.preencherIds(ps, 1, lote);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        quartos.get(rs.getInt("IdQuarto")).adicionarEquipamento(
                                new Equipamento(rs.getInt("IdEquipamento"), rs.getString("Nome")));
                    }
                }
            }
        });
    }

    /** Lê os produtos do stock de todos os quartos de {@code quartos}, com a quantidade (S6-05), de uma vez. */
    private static void carregarProdutos(Connection conn, Map<Integer, Quarto> quartos) throws SQLException {
        SqlUtil.emLotes(quartos.keySet(), (lote, marcas) -> {
            String sql = "SELECT qp.IdQuarto, qp.Quantidade, a.IdArtigo, a.Nome, a.Unidade, a.QuantidadeAtual, "
                    + "a.Consumivel FROM dbo.QuartoProduto qp JOIN dbo.Artigo a ON a.IdArtigo = qp.IdArtigo "
                    + "WHERE qp.IdQuarto IN (" + marcas + ") ORDER BY qp.IdQuarto, a.Nome";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                SqlUtil.preencherIds(ps, 1, lote);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Artigo artigo = new Artigo(rs.getInt("IdArtigo"), rs.getString("Nome"),
                                rs.getString("Unidade"), rs.getInt("QuantidadeAtual"));
                        artigo.setConsumivel(rs.getBoolean("Consumivel"));
                        quartos.get(rs.getInt("IdQuarto")).definirProduto(
                                new ProdutoQuarto(artigo, rs.getInt("Quantidade")));
                    }
                }
            }
        });
    }

    private static void gravarProdutos(Connection conn, int idQuarto, List<ProdutoQuarto> produtos)
            throws SQLException {
        for (ProdutoQuarto produto : produtos) {
            if (produto.getArtigo().getId() <= 0) {
                throw new DAOException("O produto '" + produto.getArtigo().getNome()
                        + "' não está guardado no stock.");
            }
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO dbo.QuartoProduto (IdQuarto, IdArtigo, Quantidade) VALUES (?, ?, ?)")) {
            for (ProdutoQuarto produto : produtos) {
                ps.setInt(1, idQuarto);
                ps.setInt(2, produto.getArtigo().getId());
                ps.setInt(3, produto.getQuantidade());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    /** Ids dos equipamentos do quarto (sem repetidos); todos têm de existir já no catálogo. */
    private static Set<Integer> idsDosEquipamentos(Quarto quarto) {
        Set<Integer> ids = new LinkedHashSet<>();
        for (Equipamento equipamento : quarto.getEquipamentos()) {
            if (equipamento.getId() <= 0) {
                throw new DAOException("O equipamento '" + equipamento.getNome()
                        + "' ainda não está guardado; escolha um equipamento do catálogo.");
            }
            ids.add(equipamento.getId());
        }
        return ids;
    }

    private static void gravarEquipamentos(Connection conn, int idQuarto, Set<Integer> idsEquipamentos)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO dbo.Quarto_Equipamento (IdQuarto, IdEquipamento) VALUES (?, ?)")) {
            for (int idEquipamento : idsEquipamentos) {
                ps.setInt(1, idQuarto);
                ps.setInt(2, idEquipamento);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }
}
