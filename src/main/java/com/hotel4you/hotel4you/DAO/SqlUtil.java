package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.DAO.db.DBConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Pequenas funções partilhadas pelos DAO SQL (só existem para não repetir código de JDBC).
 * Visível apenas dentro do pacote DAO: nenhuma outra camada deve tocar em JDBC.
 */
final class SqlUtil {

    /** Preenche os parâmetros {@code ?} de um {@link PreparedStatement}. */
    @FunctionalInterface
    interface Preparador {
        void preparar(PreparedStatement ps) throws SQLException;
    }

    /** Trabalho feito dentro de uma transação, com a ligação dessa transação (S9-04). */
    @FunctionalInterface
    interface Transacao<T> {
        T executar(Connection conn) throws SQLException;
    }

    /** Lê um lote de ids com uma consulta {@code ... IN (marcas)}. */
    @FunctionalInterface
    interface Lote {
        void ler(List<Integer> ids, String marcas) throws SQLException;
    }

    /**
     * Máximo de ids por consulta {@code IN (...)}. O SQL Server aceita no máximo 2100 parâmetros por
     * consulta; com 1000 fica margem para outros parâmetros.
     */
    static final int MAX_IDS_POR_CONSULTA = 1000;

    private SqlUtil() {
    }

    /**
     * Lê vários registos de uma vez, com {@code WHERE Id IN (?, ?, ...)}, em vez de uma consulta por
     * registo (S7-05). Em dados móveis cada consulta é uma ida e volta à rede; ler 50 reservas uma a uma
     * chegava a fazer perto de 200 consultas. Os ids repetidos são lidos uma só vez e, se forem mais de
     * {@link #MAX_IDS_POR_CONSULTA}, são divididos em lotes.
     *
     * @param ids  ids a ler (pode ter repetidos; vazio não faz nenhuma consulta)
     * @param lote recebe cada lote e as marcas {@code ?, ?, ...} a pôr no {@code IN}
     * @throws SQLException se uma consulta falhar
     */
    static void emLotes(Collection<Integer> ids, Lote lote) throws SQLException {
        List<Integer> unicos = new ArrayList<>(new LinkedHashSet<>(ids));
        for (int inicio = 0; inicio < unicos.size(); inicio += MAX_IDS_POR_CONSULTA) {
            List<Integer> parte = unicos.subList(inicio, Math.min(inicio + MAX_IDS_POR_CONSULTA, unicos.size()));
            lote.ler(parte, String.join(", ", Collections.nCopies(parte.size(), "?")));
        }
    }

    /**
     * Preenche os {@code ?} de um {@code IN (...)} com os ids, a partir da posição {@code primeiro}.
     *
     * @return a posição do parâmetro seguinte
     */
    static int preencherIds(PreparedStatement ps, int primeiro, List<Integer> ids) throws SQLException {
        int indice = primeiro;
        for (int id : ids) {
            ps.setInt(indice++, id);
        }
        return indice;
    }

    /**
     * Executa um INSERT e devolve o identificador gerado pela base de dados.
     *
     * @param conn ligação (pode estar dentro de uma transação)
     * @param sql  INSERT com parâmetros {@code ?}
     * @param p    preenche os parâmetros
     * @return o id gerado (IDENTITY)
     * @throws SQLException se o INSERT falhar ou não devolver id
     */
    static int inserirComId(Connection conn, String sql, Preparador p) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            p.preparar(ps);
            ps.executeUpdate();
            try (ResultSet chaves = ps.getGeneratedKeys()) {
                if (!chaves.next()) {
                    throw new SQLException("A base de dados não devolveu o identificador gerado.");
                }
                return chaves.getInt(1);
            }
        }
    }

    /**
     * Executa um UPDATE ou DELETE.
     *
     * @param conn ligação
     * @param sql  instrução com parâmetros {@code ?}
     * @param p    preenche os parâmetros
     * @return número de linhas afetadas
     * @throws SQLException se a instrução falhar
     */
    static int executar(Connection conn, String sql, Preparador p) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            p.preparar(ps);
            return ps.executeUpdate();
        }
    }

    /**
     * @param e erro SQL
     * @return {@code true} se foi violada uma restrição UNIQUE (SQL Server 2627/2601; SQLState 23505)
     */
    static boolean violaUnicidade(SQLException e) {
        for (SQLException x = e; x != null; x = x.getNextException()) {
            if (x.getErrorCode() == 2627 || x.getErrorCode() == 2601 || "23505".equals(x.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    /**
     * @param e erro SQL
     * @return {@code true} se foi violada uma chave estrangeira (SQL Server 547; SQLState 23503)
     */
    static boolean violaChaveEstrangeira(SQLException e) {
        for (SQLException x = e; x != null; x = x.getNextException()) {
            if (x.getErrorCode() == 547 || "23503".equals(x.getSQLState())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Corre um trabalho numa transação (S9-04): uma ligação, {@code commit} no fim e {@code rollback} se
     * alguma parte falhar, por isso ou fica tudo gravado ou nada. Um {@link SQLException} passa a
     * {@link DAOException} com a mensagem dada; as outras exceções (ex.: "stock insuficiente") passam
     * como estão, depois do rollback.
     *
     * @param mensagemErro mensagem do {@link DAOException} se a base de dados falhar
     * @param trabalho     o que fazer na transação, com a ligação recebida
     * @param <T>          tipo do resultado
     * @return o resultado do trabalho
     * @throws DAOException se a base de dados falhar (nada fica gravado)
     */
    static <T> T emTransacao(String mensagemErro, Transacao<T> trabalho) {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                T resultado = trabalho.executar(conn);
                conn.commit();
                return resultado;
            } catch (SQLException e) {
                reverter(conn, e);
                throw new DAOException(mensagemErro, e);
            } catch (RuntimeException e) {
                reverter(conn, e);
                throw e;
            }
        } catch (SQLException e) {
            throw new DAOException(mensagemErro, e);
        }
    }

    /** Desfaz a transação em curso sem esconder o erro original. */
    static void reverter(Connection conn, Exception original) {
        try {
            conn.rollback();
        } catch (SQLException e) {
            original.addSuppressed(e);
        }
    }

    /**
     * Impede que %, _ e [ escritos pelo utilizador funcionem como caracteres especiais do LIKE
     * (a consulta tem de usar {@code ESCAPE '\\'}).
     */
    static String escaparLike(String texto) {
        return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_").replace("[", "\\[");
    }

    /** @return o texto como número inteiro, ou {@code null} se não for um número (ex.: numa pesquisa) */
    static Integer inteiroOuNulo(String texto) {
        try {
            return Integer.valueOf(texto.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Grava um {@link LocalDateTime} que pode ser {@code null}. */
    static void definirDataHora(PreparedStatement ps, int indice, LocalDateTime valor) throws SQLException {
        if (valor == null) {
            ps.setNull(indice, Types.TIMESTAMP);
        } else {
            ps.setTimestamp(indice, Timestamp.valueOf(valor));
        }
    }

    /** Lê um {@link LocalDateTime} que pode ser {@code null}. */
    static LocalDateTime lerDataHora(ResultSet rs, String coluna) throws SQLException {
        Timestamp t = rs.getTimestamp(coluna);
        return t == null ? null : t.toLocalDateTime();
    }
}
