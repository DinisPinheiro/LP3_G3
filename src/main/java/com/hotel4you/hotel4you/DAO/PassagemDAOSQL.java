package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.DAO.db.DBConnection;
import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Model.Passagem;
import com.hotel4you.hotel4you.Model.enums.Perfil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * {@link PassagemDAO} sobre as tabelas {@code dbo.LocalHotel} e {@code dbo.Passagem}
 * (script {@code EsquemaDB_S6_picagem_completa.sql}; a coluna {@code ExigeServico} vem de
 * {@code EsquemaDB_S8_locais_servicos.sql}). Cada operação abre uma só ligação (S6-01).
 */
public class PassagemDAOSQL implements PassagemDAO {

    private static final java.util.logging.Logger LOG =
            java.util.logging.Logger.getLogger(PassagemDAOSQL.class.getName());

    private static final String SELECT_LOCAL = "SELECT IdLocal, Codigo, Nome, Piso, ExigeServico FROM dbo.LocalHotel ";

    /** Passagem com o número do cartão e (se for num quarto) o número do quarto. */
    private static final String SELECT_PASSAGEM =
            "SELECT p.IdPassagem, p.IdCartao, c.Numero, p.IdQuarto, q.Numero AS NumeroQuarto, "
                    + "p.Local, p.DataHora "
                    + "FROM dbo.Passagem p "
                    + "JOIN dbo.CartaoMagnetico c ON p.IdCartao = c.IdCartao "
                    + "LEFT JOIN dbo.Quarto q ON p.IdQuarto = q.IdQuarto ";

    private static final String ORDEM = "ORDER BY p.DataHora DESC, p.IdPassagem DESC";

    /** Códigos de erro do SQL Server para "Invalid column name" (207) e "Invalid object name" (208). */
    private static final int ERRO_COLUNA_INEXISTENTE = 207;
    private static final int ERRO_TABELA_INEXISTENTE = 208;

    @Override
    public Passagem inserir(Passagem passagem) {
        String sql = "INSERT INTO dbo.Passagem (IdCartao, IdQuarto, Local, DataHora) VALUES (?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection()) {
            int id = SqlUtil.inserirComId(conn, sql, ps -> {
                ps.setInt(1, passagem.getIdCartao());
                if (passagem.getIdQuarto() == null) {
                    ps.setNull(2, Types.INTEGER);
                } else {
                    ps.setInt(2, passagem.getIdQuarto());
                }
                ps.setString(3, passagem.getLocal());
                ps.setTimestamp(4, Timestamp.valueOf(passagem.getDataHora()));
            });
            passagem.setId(id);
            return passagem;
        } catch (SQLException e) {
            throw erro("Não foi possível registar a passagem.", e);
        }
    }

    @Override
    public List<LocalHotel> listarLocais() {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SELECT_LOCAL + "ORDER BY IdLocal");
             ResultSet rs = ps.executeQuery()) {
            List<LocalHotel> locais = new ArrayList<>();
            while (rs.next()) {
                locais.add(mapearLocal(rs));
            }
            return locais;
        } catch (SQLException e) {
            throw erro("Não foi possível consultar os locais do hotel.", e);
        }
    }

    @Override
    public LocalHotel inserirLocal(LocalHotel local) {
        String sql = "INSERT INTO dbo.LocalHotel (Codigo, Nome, Piso, ExigeServico) VALUES (?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection()) {
            int id = SqlUtil.inserirComId(conn, sql, ps -> preencherLocal(ps, local));
            return new LocalHotel(id, local.getCodigo(), local.getNome(), local.getPiso(), local.isExigeServico());
        } catch (SQLException e) {
            if (SqlUtil.violaUnicidade(e)) {
                throw new DAOException("Já existe um local com o código '" + local.getCodigo() + "'.", e);
            }
            throw erro("Não foi possível guardar o local.", e);
        }
    }

    @Override
    public void atualizarLocal(LocalHotel local) {
        // O código não se altera: as passagens e os acessos por perfil referem-no.
        String sql = "UPDATE dbo.LocalHotel SET Nome = ?, Piso = ?, ExigeServico = ? WHERE Codigo = ?";
        try (Connection conn = DBConnection.getConnection()) {
            int linhas = SqlUtil.executar(conn, sql, ps -> {
                ps.setString(1, local.getNome());
                if (local.getPiso() == null) {
                    ps.setNull(2, Types.SMALLINT);
                } else {
                    ps.setInt(2, local.getPiso());
                }
                ps.setBoolean(3, local.isExigeServico());
                ps.setString(4, local.getCodigo());
            });
            if (linhas == 0) {
                throw new DAOException("O local '" + local.getCodigo() + "' não existe.");
            }
        } catch (SQLException e) {
            throw erro("Não foi possível atualizar o local.", e);
        }
    }

    @Override
    public void removerLocal(String codigo) {
        try (Connection conn = DBConnection.getConnection()) {
            int linhas = SqlUtil.executar(conn, "DELETE FROM dbo.LocalHotel WHERE Codigo = ?", ps -> ps.setString(1, codigo));
            if (linhas == 0) {
                throw new DAOException("O local '" + codigo + "' não existe.");
            }
        } catch (SQLException e) {
            if (SqlUtil.violaChaveEstrangeira(e)) {
                throw new DAOException("O local já tem passagens, serviços ou acessos ligados e não pode ser removido.", e);
            }
            throw erro("Não foi possível remover o local.", e);
        }
    }

    @Override
    public Optional<LocalHotel> procurarLocal(String codigo) {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SELECT_LOCAL + "WHERE Codigo = ?")) {
            ps.setString(1, codigo);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapearLocal(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw erro("Não foi possível consultar o local.", e);
        }
    }

    /** Lê a tabela dbo.AcessoPerfil: que locais cada perfil pode picar. */
    @Override
    public Map<Perfil, Set<String>> listarAcessosPorPerfil() {
        String sql = "SELECT Perfil, CodigoLocal FROM dbo.AcessoPerfil";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            Map<Perfil, Set<String>> acessos = new EnumMap<>(Perfil.class);
            while (rs.next()) {
                try {
                    Perfil perfil = Perfil.valueOf(rs.getString("Perfil").trim().toUpperCase(Locale.ROOT));
                    String local = rs.getString("CodigoLocal").trim().toUpperCase(Locale.ROOT);
                    acessos.computeIfAbsent(perfil, p -> new HashSet<>()).add(local);
                } catch (IllegalArgumentException perfilDesconhecido) {
                    // Linha de um perfil que a aplicação não conhece: não conta, mas fica o aviso (S9-04).
                    LOG.warning("Acesso de um perfil desconhecido ignorado: " + rs.getString("Perfil"));
                }
            }
            return acessos;
        } catch (SQLException e) {
            throw erro("Não foi possível consultar os acessos por perfil.", e);
        }
    }

    @Override
    public List<Passagem> listarPorCartao(int numeroCartao) {
        return consultar(SELECT_PASSAGEM + "WHERE c.Numero = ? " + ORDEM, ps -> ps.setInt(1, numeroCartao));
    }

    @Override
    public List<Passagem> listarPorQuarto(int numeroQuarto) {
        return consultar(SELECT_PASSAGEM + "WHERE q.Numero = ? " + ORDEM, ps -> ps.setInt(1, numeroQuarto));
    }

    @Override
    public List<Passagem> listarPorLocal(String codigoLocal) {
        return consultar(SELECT_PASSAGEM + "WHERE p.Local = ? " + ORDEM, ps -> ps.setString(1, codigoLocal));
    }

    private List<Passagem> consultar(String sql, SqlUtil.Preparador preparador) {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            preparador.preparar(ps);
            try (ResultSet rs = ps.executeQuery()) {
                List<Passagem> passagens = new ArrayList<>();
                while (rs.next()) {
                    passagens.add(mapearPassagem(rs));
                }
                return passagens;
            }
        } catch (SQLException e) {
            throw erro("Não foi possível consultar as passagens.", e);
        }
    }

    /**
     * Cria o erro a mostrar ao utilizador. Se a base de dados ainda não tem a tabela dos locais
     * (erro 208) ou as colunas novas (erro 207), diz qual é o script que falta correr.
     */
    private static DAOException erro(String mensagem, SQLException e) {
        if (e.getErrorCode() == ERRO_TABELA_INEXISTENTE || e.getErrorCode() == ERRO_COLUNA_INEXISTENTE) {
            return new DAOException("A base de dados ainda não tem a picagem de cartão completa nem os locais ligados "
                    + "aos serviços. Execute os scripts DATABASE/EsquemaDB_S6_picagem_completa.sql e "
                    + "DATABASE/EsquemaDB_S8_locais_servicos.sql na base de dados.", e);
        }
        return new DAOException(mensagem, e);
    }

    private static void preencherLocal(PreparedStatement ps, LocalHotel local) throws SQLException {
        ps.setString(1, local.getCodigo());
        ps.setString(2, local.getNome());
        if (local.getPiso() == null) {
            ps.setNull(3, Types.SMALLINT);
        } else {
            ps.setInt(3, local.getPiso());
        }
        ps.setBoolean(4, local.isExigeServico());
    }

    private static LocalHotel mapearLocal(ResultSet rs) throws SQLException {
        int piso = rs.getInt("Piso");
        Integer pisoOuNulo = rs.wasNull() ? null : piso;
        return new LocalHotel(rs.getInt("IdLocal"), rs.getString("Codigo"), rs.getString("Nome"), pisoOuNulo,
                rs.getBoolean("ExigeServico"));
    }

    private static Passagem mapearPassagem(ResultSet rs) throws SQLException {
        int idQuarto = rs.getInt("IdQuarto");
        Integer quarto = rs.wasNull() ? null : idQuarto;
        int numeroQuarto = rs.getInt("NumeroQuarto");
        Integer numero = rs.wasNull() ? null : numeroQuarto;
        return new Passagem(
                rs.getInt("IdPassagem"),
                rs.getInt("IdCartao"),
                rs.getInt("Numero"),
                quarto,
                numero,
                rs.getString("Local"),
                rs.getTimestamp("DataHora").toLocalDateTime());
    }
}
