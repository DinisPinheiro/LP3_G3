package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.DAO.db.DBConnection;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.ImportacaoFornecedor;
import com.hotel4you.hotel4you.Model.LinhaImportacao;
import com.hotel4you.hotel4you.Model.enums.EstadoImportacao;
import com.hotel4you.hotel4you.Model.enums.FormatoFicheiro;

import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * {@link ImportacaoDAO} sobre a tabela {@code dbo.ImportacaoFornecedor}.
 */
public class ImportacaoDAOSQL implements ImportacaoDAO {

    private static final String SELECIONAR =
            "SELECT i.IdImportacao, i.NomeFicheiro, i.NumeroEncomenda, i.Formato, i.Estado, i.DataImportacao, "
                    + "i.IdDecisor, i.DataDecisao, i.DataEncomenda, i.Moeda, i.TotalLinhas, i.TotalTaxas, "
                    + "i.TotalComTaxas, f.IdFornecedor, f.Nome, f.Nif, f.Contacto, f.Morada, "
                    + "f.CodigoPostal, f.Cidade, f.IdUtilizador "
                    + "FROM dbo.ImportacaoFornecedor i JOIN dbo.Fornecedor f ON f.IdFornecedor = i.IdFornecedor ";
    private static final String ORDEM = " ORDER BY i.DataImportacao DESC, i.IdImportacao DESC";

    @Override
    public ImportacaoFornecedor inserir(ImportacaoFornecedor importacao) {
        try (Connection conn = DBConnection.getConnection()) {
            // Cabeçalho e linhas na mesma transação: ou fica tudo guardado ou nada.
            conn.setAutoCommit(false);
            try {
                int id = inserirCabecalho(conn, importacao);
                inserirLinhas(conn, id, importacao.getLinhas());
                conn.commit();
                importacao.setId(id);
                return importacao;
            } catch (SQLException | RuntimeException e) {
                SqlUtil.reverter(conn, e);   // S9-04: sem esconder o erro original
                throw e;
            }
        } catch (SQLException e) {
            if (SqlUtil.violaUnicidade(e)) {
                throw new DAOException("A encomenda " + importacao.getNumeroEncomenda()
                        + " já foi enviada por este fornecedor. Não é possível enviá-la outra vez.", e);
            }
            throw new DAOException("Não foi possível guardar o ficheiro importado.", e);
        }
    }

    private static int inserirCabecalho(Connection conn, ImportacaoFornecedor importacao) throws SQLException {
        String sql = "INSERT INTO dbo.ImportacaoFornecedor (IdFornecedor, NomeFicheiro, NumeroEncomenda, Formato, "
                + "Estado, DataImportacao, DataEncomenda, Moeda, TotalLinhas, TotalTaxas, TotalComTaxas) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, importacao.getFornecedor().getId());
            ps.setString(2, importacao.getNomeFicheiro());
            ps.setString(3, importacao.getNumeroEncomenda());
            ps.setString(4, importacao.getFormato().name());
            ps.setString(5, importacao.getEstado().name());
            SqlUtil.definirDataHora(ps, 6, importacao.getDataImportacao());
            if (importacao.getDataEncomenda() == null) {
                ps.setNull(7, Types.DATE);
            } else {
                ps.setDate(7, Date.valueOf(importacao.getDataEncomenda()));
            }
            ps.setString(8, importacao.getMoeda());
            ps.setBigDecimal(9, importacao.getTotalLinhas());
            ps.setBigDecimal(10, importacao.getTotalTaxas());
            ps.setBigDecimal(11, importacao.getTotalComTaxas());
            ps.executeUpdate();
            try (ResultSet chaves = ps.getGeneratedKeys()) {
                if (!chaves.next()) {
                    throw new SQLException("A base de dados não devolveu o identificador gerado.");
                }
                return chaves.getInt(1);
            }
        }
    }

    private static void inserirLinhas(Connection conn, int idImportacao, List<LinhaImportacao> linhas)
            throws SQLException {
        String sql = "INSERT INTO dbo.ImportacaoFornecedorLinha (IdImportacao, Numero, CodigoProduto, Descricao, "
                + "Quantidade, Unidade, PrecoUnitario, PorQuantidade, UnidadePreco, TaxaPercent, ValorSemTaxa, "
                + "ValorTaxa, TotalLinha) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (LinhaImportacao linha : linhas) {
                ps.setInt(1, idImportacao);
                ps.setInt(2, linha.getNumero());
                ps.setString(3, linha.getCodigoProduto());
                ps.setString(4, linha.getDescricao());
                ps.setInt(5, linha.getQuantidade());
                ps.setString(6, linha.getUnidade());
                ps.setBigDecimal(7, linha.getPrecoUnitario());
                ps.setInt(8, linha.getPorQuantidade());
                ps.setString(9, linha.getUnidadePreco());
                ps.setInt(10, linha.getTaxaPercent());
                ps.setBigDecimal(11, linha.getValorSemTaxa());
                ps.setBigDecimal(12, linha.getValorTaxa());
                ps.setBigDecimal(13, linha.getTotalLinha());
                ps.executeUpdate();
            }
        }
    }

    @Override
    public List<LinhaImportacao> listarLinhas(int idImportacao) {
        String sql = "SELECT Numero, CodigoProduto, Descricao, Quantidade, Unidade, PrecoUnitario, PorQuantidade, "
                + "UnidadePreco, TaxaPercent, ValorSemTaxa, ValorTaxa, TotalLinha "
                + "FROM dbo.ImportacaoFornecedorLinha WHERE IdImportacao = ? ORDER BY Numero, IdLinha";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idImportacao);
            try (ResultSet rs = ps.executeQuery()) {
                List<LinhaImportacao> linhas = new ArrayList<>();
                while (rs.next()) {
                    linhas.add(new LinhaImportacao(rs.getInt("Numero"), rs.getString("CodigoProduto"),
                            rs.getString("Descricao"), rs.getInt("Quantidade"), rs.getString("Unidade"),
                            rs.getBigDecimal("PrecoUnitario"), rs.getInt("PorQuantidade"),
                            rs.getString("UnidadePreco"), rs.getInt("TaxaPercent"),
                            rs.getBigDecimal("ValorSemTaxa"), rs.getBigDecimal("ValorTaxa"),
                            rs.getBigDecimal("TotalLinha")));
                }
                return linhas;
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível consultar as linhas da importação.", e);
        }
    }

    @Override
    public byte[] lerConteudoAntigo(int idImportacao) {
        String sql = "SELECT Conteudo FROM dbo.ImportacaoFornecedor WHERE IdImportacao = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, idImportacao);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getBytes("Conteudo");
                }
                return null;
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível ler o ficheiro guardado.", e);
        }
    }

    @Override
    public Optional<ImportacaoFornecedor> procurarPorId(int id) {
        List<ImportacaoFornecedor> lista = consultar(SELECIONAR + "WHERE i.IdImportacao = ?", ps -> ps.setInt(1, id));
        return lista.isEmpty() ? Optional.empty() : Optional.of(lista.get(0));
    }

    @Override
    public List<ImportacaoFornecedor> listar(EstadoImportacao estado) {
        if (estado == null) {
            return consultar(SELECIONAR + ORDEM, ps -> { });
        }
        return consultar(SELECIONAR + "WHERE i.Estado = ?" + ORDEM, ps -> ps.setString(1, estado.name()));
    }

    @Override
    public List<ImportacaoFornecedor> listarDoFornecedor(int idFornecedor) {
        return consultar(SELECIONAR + "WHERE i.IdFornecedor = ?" + ORDEM, ps -> ps.setInt(1, idFornecedor));
    }

    @Override
    public void guardarDecisao(ImportacaoFornecedor importacao) {
        try (Connection conn = DBConnection.getConnection()) {
            guardarDecisao(conn, importacao);
        } catch (SQLException e) {
            throw new DAOException("Não foi possível guardar a decisão sobre o ficheiro.", e);
        }
    }

    /**
     * Guarda a decisão com a ligação {@code conn}, dentro da transação de quem chama (ex.: a aprovação com
     * entrada em stock, S9-04). Só muda um ficheiro que ainda esteja pendente.
     *
     * @throws DAOException se o ficheiro não existir ou já tiver sido aprovado ou rejeitado
     */
    static void guardarDecisao(Connection conn, ImportacaoFornecedor importacao) throws SQLException {
        String sql = "UPDATE dbo.ImportacaoFornecedor SET Estado = ?, IdDecisor = ?, DataDecisao = ? "
                + "WHERE IdImportacao = ? AND Estado = 'PENDENTE'";
        int linhas = SqlUtil.executar(conn, sql, ps -> {
            ps.setString(1, importacao.getEstado().name());
            ps.setInt(2, importacao.getIdDecisor());
            SqlUtil.definirDataHora(ps, 3, importacao.getDataDecisao());
            ps.setInt(4, importacao.getId());
        });
        if (linhas == 0) {
            throw new DAOException("O ficheiro não existe ou já foi aprovado ou rejeitado por outro utilizador.");
        }
    }

    private List<ImportacaoFornecedor> consultar(String sql, SqlUtil.Preparador p) {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            p.preparar(ps);
            try (ResultSet rs = ps.executeQuery()) {
                List<ImportacaoFornecedor> lista = new ArrayList<>();
                while (rs.next()) {
                    lista.add(mapear(rs));
                }
                return lista;
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível consultar os ficheiros importados.", e);
        }
    }

    private static ImportacaoFornecedor mapear(ResultSet rs) throws SQLException {
        Fornecedor fornecedor = new Fornecedor(rs.getInt("IdFornecedor"), rs.getString("Nome"), rs.getString("Nif"),
                rs.getString("Contacto"), rs.getString("Morada"), rs.getString("CodigoPostal"),
                rs.getString("Cidade"), rs.getInt("IdUtilizador"));
        ImportacaoFornecedor importacao = new ImportacaoFornecedor(rs.getInt("IdImportacao"), fornecedor, rs.getString("NomeFicheiro"),
                FormatoFicheiro.valueOf(rs.getString("Formato").trim()),
                rs.getString("NumeroEncomenda"),
                SqlUtil.lerDataHora(rs, "DataImportacao"), EstadoImportacao.valueOf(rs.getString("Estado")),
                rs.getInt("IdDecisor"), SqlUtil.lerDataHora(rs, "DataDecisao"));
        Date dataEncomenda = rs.getDate("DataEncomenda");
        if (dataEncomenda != null) {
            importacao.definirCabecalho(dataEncomenda.toLocalDate(), rs.getString("Moeda"),
                    rs.getBigDecimal("TotalLinhas"), rs.getBigDecimal("TotalTaxas"),
                    rs.getBigDecimal("TotalComTaxas"));
        }
        return importacao;
    }
}
