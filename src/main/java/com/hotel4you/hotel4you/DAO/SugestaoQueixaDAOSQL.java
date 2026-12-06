package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.DAO.db.DBConnection;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.SugestaoQueixa;
import com.hotel4you.hotel4you.Model.enums.EstadoSugestao;
import com.hotel4you.hotel4you.Model.enums.TipoSugestao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * {@link SugestaoQueixaDAO} sobre o SQL Server (S8-02), tabela {@code dbo.SugestaoReclamacao}.
 * <p>
 * Os filtros da consulta do gestor (tipo e estado) são feitos no SQL, com {@code WHERE} e parâmetros
 * {@code ?}: só viajam pela rede as linhas pedidas. O cliente e os nomes de quem registou e de quem tratou
 * vêm na mesma consulta, com {@code JOIN}.
 */
public class SugestaoQueixaDAOSQL implements SugestaoQueixaDAO {

    private static final String SELECT = "SELECT s.IdSugestao, s.Tipo, s.Descricao, s.DataHora, s.Estado, "
            + "s.IdReserva, s.IdUtilizador, ur.Nome AS RegistadaPor, "
            + "s.DataTratamento, s.IdUtilizadorTratamento, ut.Nome AS TratadaPor, "
            + "c.IdCliente, c.Nome AS NomeCliente, c.Nif, c.Contacto "
            + "FROM dbo.SugestaoReclamacao s "
            + "JOIN dbo.Utilizador ur ON ur.IdUtilizador = s.IdUtilizador "
            + "LEFT JOIN dbo.Utilizador ut ON ut.IdUtilizador = s.IdUtilizadorTratamento "
            + "LEFT JOIN dbo.Cliente c ON c.IdCliente = s.IdCliente ";
    private static final String ORDEM = " ORDER BY s.DataHora DESC, s.IdSugestao DESC";

    @Override
    public SugestaoQueixa inserir(SugestaoQueixa sugestao) {
        String sql = "INSERT INTO dbo.SugestaoReclamacao (Tipo, Descricao, DataHora, Estado, IdCliente, IdReserva, "
                + "IdUtilizador) VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection()) {
            int id = SqlUtil.inserirComId(conn, sql, ps -> {
                ps.setString(1, sugestao.getTipo().name());
                ps.setString(2, sugestao.getDescricao());
                SqlUtil.definirDataHora(ps, 3, sugestao.getDataHora());
                ps.setString(4, sugestao.getEstado().name());
                if (sugestao.getCliente() == null) {
                    ps.setNull(5, Types.INTEGER);
                } else {
                    ps.setInt(5, sugestao.getCliente().getId());
                }
                if (sugestao.getIdReserva() == null) {
                    ps.setNull(6, Types.INTEGER);
                } else {
                    ps.setInt(6, sugestao.getIdReserva());
                }
                ps.setInt(7, sugestao.getIdRegistadaPor());
            });
            sugestao.setId(id);
            return sugestao;
        } catch (SQLException e) {
            throw new DAOException("Não foi possível guardar a sugestão ou queixa.", e);
        }
    }

    @Override
    public Optional<SugestaoQueixa> procurarPorId(int id) {
        List<SugestaoQueixa> encontradas = consultar(SELECT + "WHERE s.IdSugestao = ?", ps -> ps.setInt(1, id));
        return encontradas.isEmpty() ? Optional.empty() : Optional.of(encontradas.get(0));
    }

    /**
     * Filtros opcionais: começa com {@code WHERE 1 = 1} e acrescenta um {@code AND ... = ?} por cada filtro
     * escolhido. Os valores vão sempre nos parâmetros, nunca no texto do SQL.
     */
    @Override
    public List<SugestaoQueixa> listar(TipoSugestao tipo, EstadoSugestao estado) {
        StringBuilder sql = new StringBuilder(SELECT).append("WHERE 1 = 1");
        List<String> valores = new ArrayList<>();
        if (tipo != null) {
            sql.append(" AND s.Tipo = ?");
            valores.add(tipo.name());
        }
        if (estado != null) {
            sql.append(" AND s.Estado = ?");
            valores.add(estado.name());
        }
        sql.append(ORDEM);
        return consultar(sql.toString(), ps -> {
            for (int i = 0; i < valores.size(); i++) {
                ps.setString(i + 1, valores.get(i));
            }
        });
    }

    @Override
    public void atualizarEstado(SugestaoQueixa sugestao) {
        String sql = "UPDATE dbo.SugestaoReclamacao SET Estado = ?, DataTratamento = ?, IdUtilizadorTratamento = ? "
                + "WHERE IdSugestao = ?";
        try (Connection conn = DBConnection.getConnection()) {
            int linhas = SqlUtil.executar(conn, sql, ps -> {
                ps.setString(1, sugestao.getEstado().name());
                SqlUtil.definirDataHora(ps, 2, sugestao.getDataTratamento());
                if (sugestao.getIdTratadaPor() == null) {
                    ps.setNull(3, Types.INTEGER);
                } else {
                    ps.setInt(3, sugestao.getIdTratadaPor());
                }
                ps.setInt(4, sugestao.getId());
            });
            if (linhas == 0) {
                throw new DAOException("A sugestão ou queixa n.º " + sugestao.getId() + " não existe.");
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível guardar o estado da sugestão ou queixa.", e);
        }
    }

    private List<SugestaoQueixa> consultar(String sql, SqlUtil.Preparador p) {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            p.preparar(ps);
            List<SugestaoQueixa> lista = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    lista.add(mapear(rs));
                }
            }
            return lista;
        } catch (SQLException e) {
            throw new DAOException("Não foi possível consultar as sugestões e queixas.", e);
        }
    }

    private static SugestaoQueixa mapear(ResultSet rs) throws SQLException {
        int idCliente = rs.getInt("IdCliente");
        Cliente cliente = rs.wasNull() ? null
                : new Cliente(idCliente, rs.getString("NomeCliente"), rs.getString("Nif"), rs.getString("Contacto"));
        int idReserva = rs.getInt("IdReserva");
        Integer reserva = rs.wasNull() ? null : idReserva;
        int idTratadaPor = rs.getInt("IdUtilizadorTratamento");
        Integer tratadaPor = rs.wasNull() ? null : idTratadaPor;
        return new SugestaoQueixa(rs.getInt("IdSugestao"), TipoSugestao.valueOf(rs.getString("Tipo")),
                rs.getString("Descricao"), SqlUtil.lerDataHora(rs, "DataHora"),
                EstadoSugestao.valueOf(rs.getString("Estado")), cliente, reserva, rs.getInt("IdUtilizador"),
                rs.getString("RegistadaPor"), SqlUtil.lerDataHora(rs, "DataTratamento"), tratadaPor,
                rs.getString("TratadaPor"));
    }
}
