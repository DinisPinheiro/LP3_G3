package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.DAO.db.DBConnection;
import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.ConsumoServico;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.ProdutoReserva;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.enums.EstadoReserva;
import com.hotel4you.hotel4you.Model.enums.TipoCobranca;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * {@link ReservaDAO} sobre a tabela {@code dbo.Reserva}. O cliente, o quarto e o cartão de cada
 * reserva são lidos na mesma ligação da consulta das reservas (com o {@link ClienteDAOSQL}, o
 * {@link QuartoDAOSQL} e o {@link CartaoDAOSQL}), para que cada consulta abra uma só ligação (S6-01).
 * <p>
 * Os serviços e extras da reserva ficam em {@code dbo.ConsumoServico} e os produtos do stock em
 * {@code dbo.ReservaProduto} (S5-06). Os preços em vigor na criação ficam guardados em
 * {@code dbo.Reserva} (PrecoBaseNoite, ValorVistaNoite) e em {@code dbo.ConsumoServico}
 * (ValorUnitario, Cobranca), para não mudarem quando o gestor altera os valores (S5-09).
 * Estas colunas e tabelas são criadas por {@code DATABASE/EsquemaDB_S5_servicos_produtos_reserva.sql}.
 */
public class ReservaDAOSQL implements ReservaDAO {

    /**
     * S9-01: a reserva, o cliente, o quarto (com o valor da vista) e o cartão vêm numa só consulta, com
     * {@code JOIN}. Os filtros (id, cliente, estados, pesquisa) são acrescentados no {@code WHERE}.
     * As colunas do cartão têm outro nome porque o quarto também tem {@code Numero} e {@code Ativo}.
     */
    private static final String SELECT = "SELECT r.IdReserva, r.IdCliente, r.IdQuarto, r.DataEntrada, r.DataSaida, "
            + "r.Estado, r.DataCheckIn, r.DataCheckOut, r.IdCartao, r.PrecoBaseNoite, r.ValorVistaNoite, r.TicketEstacionamento, r.ValorTotal, "
            + "c.Nome, c.Nif, c.Contacto, "
            + "q.Numero, q.Piso, q.Local, q.Tipo, q.PrecoBase, q.Vista, q.Ativo, q.PrecoPersonalizado, "
            + "q.EquipamentosPersonalizados, sv.Valor AS SuplementoVista, "
            + "ca.Numero AS CartaoNumero, ca.Mestre AS CartaoMestre, ca.Ativo AS CartaoAtivo, "
            + "ca.IdUtilizador AS CartaoDono "
            + "FROM dbo.Reserva r "
            + "JOIN dbo.Cliente c ON c.IdCliente = r.IdCliente "
            + "JOIN dbo.Quarto q ON q.IdQuarto = r.IdQuarto "
            + "LEFT JOIN dbo.SuplementoVista sv ON sv.Vista = q.Vista "
            + "LEFT JOIN dbo.CartaoMagnetico ca ON ca.IdCartao = r.IdCartao ";
    private static final String ORDEM = " ORDER BY r.DataEntrada DESC, r.IdReserva DESC";
    private static final String ESTADOS_ATIVOS = "('PENDENTE', 'CHECK_IN')";
    private static final String SQL_SOBREPOSICAO = "SELECT COUNT(*) FROM dbo.Reserva WHERE IdQuarto = ? AND Estado IN "
            + ESTADOS_ATIVOS + " AND DataEntrada < ? AND DataSaida > ?";
    private static final String SQL_SOBREPOSICAO_OUTRAS = SQL_SOBREPOSICAO + " AND IdReserva <> ?";
    private static final String SQL_INSERIR_SERVICO = "INSERT INTO dbo.ConsumoServico "
            + "(IdReserva, IdServico, Quantidade, Data, ValorUnitario, Cobranca) VALUES (?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERIR_PRODUTO =
            "INSERT INTO dbo.ReservaProduto (IdReserva, IdArtigo, Quantidade) VALUES (?, ?, ?)";
    /** Primeiro artigo da reserva cujo stock do hotel não chega para tudo o que está usado em reservas. */
    private static final String SQL_ARTIGO_SEM_STOCK = "SELECT TOP 1 a.Nome FROM dbo.Artigo a "
            + "WHERE a.IdArtigo IN (SELECT IdArtigo FROM dbo.ReservaProduto WHERE IdReserva = ?) "
            + "AND a.QuantidadeAtual < " + StockDAOSQL.SQL_USADO_EM_RESERVAS;
    /** Serviços de várias reservas (o {@code IN} é completado com as marcas de cada lote). */
    private static final String SQL_SERVICOS_DAS_RESERVAS = "SELECT cs.IdReserva, cs.Quantidade, cs.Data, "
            + "cs.ValorUnitario AS ValorGuardado, cs.Cobranca AS CobrancaGuardada, "
            + ServicoDAOSQL.COLUNAS + " "
            + "FROM dbo.ConsumoServico cs JOIN dbo.Servico s ON s.IdServico = cs.IdServico"
            + ServicoDAOSQL.JUNCAO_PRODUTO
            + ServicoDAOSQL.JUNCAO_LOCAL + " "
            + "WHERE cs.IdReserva IN (%s) ORDER BY cs.IdReserva, cs.IdConsumo";
    /** Produtos do stock de várias reservas (o {@code IN} é completado com as marcas de cada lote). */
    private static final String SQL_PRODUTOS_DAS_RESERVAS = "SELECT rp.IdReserva, rp.Quantidade, "
            + "a.IdArtigo, a.Nome, a.Unidade, a.QuantidadeAtual "
            + "FROM dbo.ReservaProduto rp JOIN dbo.Artigo a ON a.IdArtigo = rp.IdArtigo "
            + "WHERE rp.IdReserva IN (%s) ORDER BY rp.IdReserva, rp.IdReservaProduto";

    @Override
    public Reserva inserir(Reserva reserva) {
        if (reserva.getCliente().getId() <= 0 || reserva.getQuarto().getId() <= 0) {
            throw new DAOException("O cliente e o quarto da reserva têm de estar guardados.");
        }
        String sql = "INSERT INTO dbo.Reserva (IdCliente, IdQuarto, DataEntrada, DataSaida, Estado, ValorTotal, "
                + "DataCheckIn, DataCheckOut, PrecoBaseNoite, ValorVistaNoite, TicketEstacionamento) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            conn.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            try {
                if (contarSobreposicoes(conn, reserva.getQuarto().getId(), reserva.getDataEntrada(),
                        reserva.getDataSaida()) > 0) {
                    conn.rollback();
                    throw new DAOException("O " + reserva.getQuarto() + " já está reservado entre "
                            + reserva.getDataEntrada() + " e " + reserva.getDataSaida() + ".");
                }
                int id = SqlUtil.inserirComId(conn, sql, ps -> {
                    ps.setInt(1, reserva.getCliente().getId());
                    ps.setInt(2, reserva.getQuarto().getId());
                    ps.setDate(3, Date.valueOf(reserva.getDataEntrada()));
                    ps.setDate(4, Date.valueOf(reserva.getDataSaida()));
                    ps.setString(5, reserva.getEstado().name());
                    ps.setBigDecimal(6, valorTotal(reserva));
                    SqlUtil.definirDataHora(ps, 7, reserva.getDataCheckIn());
                    SqlUtil.definirDataHora(ps, 8, reserva.getDataCheckOut());
                    ps.setBigDecimal(9, reserva.getPrecoBaseNoite());
                    ps.setBigDecimal(10, reserva.getValorVistaNoite());
                    // S10-09: do estacionamento só se guarda o ticket ID; o valor vai no total.
                    ps.setString(11, reserva.getTicketEstacionamento() == null ? null
                            : reserva.getTicketEstacionamento().toString());
                });
                gravarServicos(conn, id, reserva.getConsumos());
                gravarProdutos(conn, id, reserva.getProdutos());
                // Com os produtos já gravados, confirma dentro da transação que o stock chega.
                String semStock = procurarArtigoSemStock(conn, id);
                if (semStock != null) {
                    conn.rollback();
                    throw new DAOException("Não há stock disponível suficiente de '" + semStock + "'.");
                }
                conn.commit();
                reserva.setId(id);
                return reserva;
            } catch (SQLException e) {
                SqlUtil.reverter(conn, e);
                throw new DAOException("Não foi possível guardar a reserva.", e);
            } catch (RuntimeException e) {
                SqlUtil.reverter(conn, e);   // S9-04: ex.: regra que falhou a meio; nada fica gravado
                throw e;
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível guardar a reserva.", e);
        }
    }

    /**
     * {@inheritDoc}
     * <p>
     * Numa reserva pendente ou com check-in os produtos também são regravados (S6-05: no check-in recebe
     * os equipamentos do quarto e na edição podem mudar as quantidades) e, na mesma transação, confirma-se
     * que o stock real chega para tudo o que está em uso.
     */
    @Override
    public void atualizar(Reserva reserva) {
        exigirCartaoGuardado(reserva);
        SqlUtil.emTransacao("Não foi possível atualizar a reserva.", conn -> {
            gravarAtualizacao(conn, reserva);
            return null;
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * S9-04: o cartão novo, a reserva (estado, data e cartão) e os produtos que passam a estar em uso
     * (baixa de stock) são gravados numa só transação. Se o stock não chegar ou outra parte falhar, é
     * feito rollback: não fica um cartão "perdido" nem uma reserva a meio.
     */
    @Override
    public void registarCheckIn(Reserva reserva, CartaoDAO cartaoDAO) {
        CartaoMagnetico cartao = reserva.getCartao();
        if (cartao == null) {
            throw new IllegalArgumentException("A reserva ainda não tem cartão.");
        }
        SqlUtil.emTransacao("Não foi possível guardar o check-in.", conn -> {
            CartaoDAOSQL.inserir(conn, cartao);
            gravarAtualizacao(conn, reserva);
            return null;
        });
    }

    /**
     * {@inheritDoc}
     * <p>
     * S9-04: o cartão desativado, a reserva e as saídas de stock dos consumíveis são gravados numa só
     * transação: ou o check-out fica feito com o stock descontado, ou nada muda.
     */
    @Override
    public void registarCheckOut(Reserva reserva, List<MovimentoStock> consumos, CartaoDAO cartaoDAO,
                                 StockDAO stockDAO) {
        registarCheckOut(reserva, consumos, cartaoDAO, stockDAO, () -> { });
    }

    @Override
    public void registarCheckOut(Reserva reserva, List<MovimentoStock> consumos, CartaoDAO cartaoDAO,
                                 StockDAO stockDAO, Runnable antesDeConfirmar) {
        exigirCartaoGuardado(reserva);
        SqlUtil.emTransacao("Não foi possível guardar o check-out.", conn -> {
            if (reserva.getCartao() != null) {
                CartaoDAOSQL.atualizar(conn, reserva.getCartao());
            }
            gravarAtualizacao(conn, reserva);
            StockDAOSQL.registarSaidas(conn, consumos);
            antesDeConfirmar.run();   // S10-11: se falhar, o rollback desfaz o check-out
            return null;
        });
    }

    private static void exigirCartaoGuardado(Reserva reserva) {
        CartaoMagnetico cartao = reserva.getCartao();
        if (cartao != null && cartao.getId() <= 0) {
            throw new DAOException("O cartão da reserva tem de estar guardado.");
        }
    }

    /**
     * Grava o estado, o valor, as datas de check-in/out e o cartão da reserva e, numa reserva pendente ou
     * com check-in, os produtos. Não faz commit: corre dentro da transação de quem chama.
     *
     * @throws DAOException se a reserva não existir ou o stock não chegar
     */
    private static void gravarAtualizacao(Connection conn, Reserva reserva) throws SQLException {
        CartaoMagnetico cartao = reserva.getCartao();
        String sql = "UPDATE dbo.Reserva SET Estado = ?, ValorTotal = ?, DataCheckIn = ?, DataCheckOut = ?, "
                + "IdCartao = ? WHERE IdReserva = ?";
        int linhas = SqlUtil.executar(conn, sql, ps -> {
            ps.setString(1, reserva.getEstado().name());
            ps.setBigDecimal(2, valorTotal(reserva));
            SqlUtil.definirDataHora(ps, 3, reserva.getDataCheckIn());
            SqlUtil.definirDataHora(ps, 4, reserva.getDataCheckOut());
            if (cartao == null) {
                ps.setNull(5, Types.INTEGER);
            } else {
                ps.setInt(5, cartao.getId());
            }
            ps.setInt(6, reserva.getId());
        });
        if (linhas == 0) {
            throw new DAOException("A reserva com id " + reserva.getId() + " não existe.");
        }
        if (reserva.podeEditarProdutos()) {
            regravarProdutos(conn, reserva);
        }
    }

    @Override
    public void cancelar(Reserva reserva, EstadoReserva estadoAnterior, List<MovimentoStock> consumos) {
        cancelar(reserva, estadoAnterior, consumos, () -> { });
    }

    @Override
    public void cancelar(Reserva reserva, EstadoReserva estadoAnterior, List<MovimentoStock> consumos,
                         Runnable antesDeConfirmar) {
        CartaoMagnetico cartao = reserva.getCartao();
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // 1. Estado da reserva (é o que liberta o quarto). "Estado = ?" garante que ninguém
                //    fez check-in ou check-out entretanto.
                String sqlReserva = "UPDATE dbo.Reserva SET Estado = ?, ValorTotal = ? "
                        + "WHERE IdReserva = ? AND Estado = ?";
                try (PreparedStatement ps = conn.prepareStatement(sqlReserva)) {
                    ps.setString(1, reserva.getEstado().name());
                    ps.setBigDecimal(2, valorTotal(reserva));
                    ps.setInt(3, reserva.getId());
                    ps.setString(4, estadoAnterior.name());
                    int linhas = ps.executeUpdate();
                    if (linhas != 1) {
                        throw new DAOException("A reserva n.º " + reserva.getId()
                                + " foi alterada entretanto ou já não existe. Atualize a lista e tente de novo.");
                    }
                }
                // 2. Cartão do check-in (fica desativado).
                if (cartao != null) {
                    String sqlCartao = "UPDATE dbo.CartaoMagnetico SET Ativo = ? WHERE IdCartao = ?";
                    try (PreparedStatement ps = conn.prepareStatement(sqlCartao)) {
                        ps.setBoolean(1, cartao.isAtivo());
                        ps.setInt(2, cartao.getId());
                        ps.executeUpdate();
                    }
                }
                // 3. Stock: saída dos consumíveis.
                StockDAOSQL.registarSaidas(conn, consumos);
                antesDeConfirmar.run();   // S10-11: se falhar, o rollback desfaz o cancelamento
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                SqlUtil.reverter(conn, e);   // S9-04: sem esconder o erro original
                throw e;
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível cancelar a reserva.", e);
        }
    }

    /**
     * Guarda os serviços atualizados e o novo valor total.
     */
    @Override
    public void atualizarServicos(Reserva reserva) {

        // Verifica o estado da reserva.
        if (!reserva.podeEditarServicos()) {
            throw new IllegalStateException("Esta reserva não pode ser editada.");
        }

        try (Connection conn = DBConnection.getConnection()) {

            // Inicia a transação.
            conn.setAutoCommit(false);
            try {
                // 1. Verifica o estado atual na base de dados.
                String sqlEstado = "SELECT Estado FROM dbo.Reserva WITH (UPDLOCK, HOLDLOCK) " + "WHERE IdReserva = ?";
                try (PreparedStatement ps = conn.prepareStatement(sqlEstado)) {
                    ps.setInt(1, reserva.getId());

                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new DAOException("A reserva não existe.");
                        }
                        String estado = rs.getString("Estado");
                        if (!estado.equals("PENDENTE") && !estado.equals("CHECK_IN")) {
                            throw new DAOException("A reserva não está ativa.");
                        }
                    }
                }

                // 2. Remove os serviços antigos da reserva.
                String sqlRemover = "DELETE FROM dbo.ConsumoServico " + "WHERE IdReserva = ?";
                try (PreparedStatement ps = conn.prepareStatement(sqlRemover)) {
                    ps.setInt(1, reserva.getId());
                    ps.executeUpdate();
                }

                // 3. Guarda os serviços da lista atualizada e os produtos do stock (S7-01: os serviços
                //    ligados ao stock, como as bebidas, mudam os produtos da reserva).
                gravarServicos(conn, reserva.getId(), reserva.getConsumos());
                regravarProdutos(conn, reserva);

                // 4. Atualiza o valor total da reserva.
                String sqlTotal = "UPDATE dbo.Reserva " + "SET ValorTotal = ? " + "WHERE IdReserva = ? AND Estado IN " + ESTADOS_ATIVOS;
                try (PreparedStatement ps = conn.prepareStatement(sqlTotal)) {
                    ps.setBigDecimal(1, valorTotal(reserva));
                    ps.setInt(2, reserva.getId());
                    int linhas = ps.executeUpdate();
                    if (linhas != 1) {throw new DAOException("Não foi possível atualizar a reserva.");
                    }
                }

                // 5. Confirma todas as alterações.
                conn.commit();

            } catch (SQLException | RuntimeException e) {
                // Se alguma operação falhar, cancela as alterações na base de dados (S9-04).
                SqlUtil.reverter(conn, e);
                throw e;
            }

        } catch (SQLException e) {
            throw new DAOException("Erro ao atualizar os serviços da reserva.", e);
        }
    }

    @Override
    public void remover(int id) {
        remover(id, () -> { });
    }

    @Override
    public void remover(int id, Runnable antesDeConfirmar) {
        Reserva reserva = procurarPorId(id)
                .orElseThrow(() -> new DAOException("A reserva com id " + id + " não existe."));
        // Regra do check-in (definida no model): uma reserva que já teve check-in nunca se apaga.
        if (!reserva.podeSerApagada()) {
            throw new DAOException("A reserva n.º " + id + " já teve check-in e não pode ser apagada.");
        }
        // "DataCheckIn IS NULL" repete a regra na própria instrução: se o check-in for feito
        // entre a leitura acima e o DELETE, a reserva não é apagada.
        // Os serviços e os produtos da reserva são apagados com ela, na mesma transação.
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                SqlUtil.executar(conn, "DELETE FROM dbo.ConsumoServico WHERE IdReserva = ?", ps -> ps.setInt(1, id));
                SqlUtil.executar(conn, "DELETE FROM dbo.ReservaProduto WHERE IdReserva = ?", ps -> ps.setInt(1, id));
                int linhas = SqlUtil.executar(conn,
                        "DELETE FROM dbo.Reserva WHERE IdReserva = ? AND DataCheckIn IS NULL", ps -> ps.setInt(1, id));
                if (linhas == 0) {
                    conn.rollback();
                    throw new DAOException("A reserva n.º " + id + " já teve check-in ou deixou de existir "
                            + "e não pode ser apagada.");
                }
                antesDeConfirmar.run();   // S10-11: se falhar, o rollback repõe a reserva
                conn.commit();
            } catch (SQLException e) {
                SqlUtil.reverter(conn, e);
                if (SqlUtil.violaChaveEstrangeira(e)) {
                    throw new DAOException("A reserva tem registos associados (reclamações) e não pode ser removida.", e);
                }
                throw new DAOException("Não foi possível remover a reserva.", e);
            } catch (RuntimeException e) {
                SqlUtil.reverter(conn, e);   // S9-04: ex.: regra que falhou a meio; nada fica gravado
                throw e;
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível remover a reserva.", e);
        }
    }

    @Override
    public Optional<Reserva> procurarPorId(int id) {
        List<Reserva> encontradas = listar(SELECT + "WHERE r.IdReserva = ?", ps -> ps.setInt(1, id));
        return encontradas.isEmpty() ? Optional.empty() : Optional.of(encontradas.get(0));
    }

    @Override
    public List<Reserva> listarTodos() {
        return listar(SELECT + ORDEM, ps -> { });
    }

    @Override
    public List<Reserva> listarPorCliente(int idCliente) {
        return listar(SELECT + "WHERE r.IdCliente = ?" + ORDEM, ps -> ps.setInt(1, idCliente));
    }

    /**
     * {@inheritDoc}
     * <p>
     * S9-01: o filtro é feito no {@code WHERE} (antes lia-se tudo e filtrava-se no controller).
     * {@code LOWER} nos dois lados para não distinguir maiúsculas de minúsculas em qualquer collation.
     */
    @Override
    public List<Reserva> pesquisar(String texto) {
        if (texto == null || texto.isBlank()) {
            return listarTodos();
        }
        String procurado = texto.trim();
        Integer numero = SqlUtil.inteiroOuNulo(procurado);
        String sql = SELECT + "WHERE LOWER(c.Nome) LIKE LOWER(?) ESCAPE '\\' "
                + "OR CAST(q.Numero AS VARCHAR(10)) LIKE ? ESCAPE '\\' "
                + "OR r.IdReserva = ?" + ORDEM;
        String padrao = "%" + SqlUtil.escaparLike(procurado) + "%";
        return listar(sql, ps -> {
            ps.setString(1, padrao);
            ps.setString(2, padrao);
            if (numero == null) {
                ps.setNull(3, Types.INTEGER);
            } else {
                ps.setInt(3, numero);
            }
        });
    }

    @Override
    public boolean existeSobreposicao(int idQuarto, LocalDate dataEntrada, LocalDate dataSaida) {
        try (Connection conn = DBConnection.getConnection()) {
            return contarSobreposicoes(conn, idQuarto, dataEntrada, dataSaida) > 0;
        } catch (SQLException e) {
            throw new DAOException("Não foi possível verificar a disponibilidade do quarto.", e);
        }
    }

    @Override
    public boolean existeSobreposicao(int idQuarto, LocalDate dataEntrada, LocalDate dataSaida,
                                      int idReservaIgnorada) {
        try (Connection conn = DBConnection.getConnection()) {
            return contarSobreposicoes(conn, idQuarto, dataEntrada, dataSaida, idReservaIgnorada) > 0;
        } catch (SQLException e) {
            throw new DAOException("Não foi possível verificar a disponibilidade do quarto.", e);
        }
    }

    /**
     * Guarda as novas datas e o novo valor total. Dentro da mesma transação confirma que a reserva
     * continua ativa e que nenhuma outra reserva ocupa o quarto nas novas datas.
     */
    @Override
    public void atualizarDatas(Reserva reserva) {
        if (!reserva.podeEditarDatas()) {
            throw new DAOException("A reserva não está ativa.");
        }
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            conn.setTransactionIsolation(Connection.TRANSACTION_SERIALIZABLE);
            try {
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT Estado FROM dbo.Reserva WITH (UPDLOCK, HOLDLOCK) WHERE IdReserva = ?")) {
                    ps.setInt(1, reserva.getId());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            throw new DAOException("A reserva n.º " + reserva.getId() + " não existe.");
                        }
                        String estado = rs.getString("Estado");
                        if (!estado.equals("PENDENTE") && !estado.equals("CHECK_IN")) {
                            throw new DAOException("A reserva não está ativa.");
                        }
                    }
                }
                if (contarSobreposicoes(conn, reserva.getQuarto().getId(), reserva.getDataEntrada(),
                        reserva.getDataSaida(), reserva.getId()) > 0) {
                    throw new DAOException("O " + reserva.getQuarto() + " já está reservado entre "
                            + reserva.getDataEntrada() + " e " + reserva.getDataSaida() + ".");
                }
                int linhas = SqlUtil.executar(conn, "UPDATE dbo.Reserva SET DataEntrada = ?, DataSaida = ?, "
                        + "ValorTotal = ? WHERE IdReserva = ? AND Estado IN " + ESTADOS_ATIVOS, ps -> {
                    ps.setDate(1, Date.valueOf(reserva.getDataEntrada()));
                    ps.setDate(2, Date.valueOf(reserva.getDataSaida()));
                    ps.setBigDecimal(3, valorTotal(reserva));
                    ps.setInt(4, reserva.getId());
                });
                if (linhas != 1) {
                    throw new DAOException("Não foi possível atualizar as datas da reserva.");
                }
                conn.commit();
            } catch (SQLException | RuntimeException e) {
                SqlUtil.reverter(conn, e);
                throw e;
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível atualizar as datas da reserva.", e);
        }
    }

    private static int contarSobreposicoes(Connection conn, int idQuarto, LocalDate entrada, LocalDate saida)
            throws SQLException {
        return contarSobreposicoes(conn, idQuarto, entrada, saida, 0);
    }

    private static int contarSobreposicoes(Connection conn, int idQuarto, LocalDate entrada, LocalDate saida,
                                           int idReservaIgnorada) throws SQLException {
        // IdReserva <> 0 é sempre verdadeiro, por isso sem reserva a ignorar a consulta conta todas.
        try (PreparedStatement ps = conn.prepareStatement(SQL_SOBREPOSICAO_OUTRAS)) {
            ps.setInt(1, idQuarto);
            ps.setDate(2, Date.valueOf(saida));
            ps.setDate(3, Date.valueOf(entrada));
            ps.setInt(4, idReservaIgnorada);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private static BigDecimal valorTotal(Reserva reserva) {
        return reserva.calcularTotal().setScale(2, RoundingMode.HALF_UP);
    }

    private static void gravarServicos(Connection conn, int idReserva, List<ConsumoServico> servicos)
            throws SQLException {
        for (ConsumoServico servico : servicos) {
            SqlUtil.executar(conn, SQL_INSERIR_SERVICO, ps -> {
                ps.setInt(1, idReserva);
                ps.setInt(2, servico.getServico().getId());
                ps.setInt(3, servico.getQuantidade());
                ps.setDate(4, Date.valueOf(servico.getData()));
                ps.setBigDecimal(5, servico.getValorUnitario());
                ps.setString(6, servico.getCobranca().name());
            });
        }
    }

    private static void gravarProdutos(Connection conn, int idReserva, List<ProdutoReserva> produtos)
            throws SQLException {
        for (ProdutoReserva produto : produtos) {
            SqlUtil.executar(conn, SQL_INSERIR_PRODUTO, ps -> {
                ps.setInt(1, idReserva);
                ps.setInt(2, produto.getArtigo().getId());
                ps.setInt(3, produto.getQuantidade());
            });
        }
    }

    /**
     * Volta a gravar os produtos do stock da reserva. Se a reserva tiver check-in (stock em uso, S7-01),
     * confirma na mesma transação que o stock real chega para tudo o que está em uso.
     */
    private static void regravarProdutos(Connection conn, Reserva reserva) throws SQLException {
        SqlUtil.executar(conn, "DELETE FROM dbo.ReservaProduto WHERE IdReserva = ?",
                ps -> ps.setInt(1, reserva.getId()));
        gravarProdutos(conn, reserva.getId(), reserva.getProdutos());
        if (reserva.usaStock()) {
            String semStock = procurarArtigoSemStock(conn, reserva.getId());
            if (semStock != null) {
                throw new DAOException("Não há stock disponível suficiente de '" + semStock + "'.");
            }
        }
    }

    /** @return o nome de um artigo da reserva sem stock suficiente, ou {@code null} se o stock chega */
    private static String procurarArtigoSemStock(Connection conn, int idReserva) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SQL_ARTIGO_SEM_STOCK)) {
            ps.setInt(1, idReserva);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString("Nome") : null;
            }
        }
    }

    /**
     * Lê as reservas numa só ligação (S6-01):
     * <ol>
     *   <li>uma consulta com {@code JOIN} traz cada reserva com o cliente, o quarto e o cartão (S9-01);</li>
     *   <li>os serviços, os produtos e os equipamentos/produtos dos quartos são lidos de uma vez para todas
     *       as reservas, com {@code IN (...)} (S7-05).</li>
     * </ol>
     * O número de consultas é sempre o mesmo, seja qual for o número de reservas (sem "uma consulta por
     * linha"). Antes da S7-05, 50 reservas eram perto de 200 consultas.
     */
    private List<Reserva> listar(String sql, SqlUtil.Preparador p) {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            p.preparar(ps);
            Map<Integer, Cliente> clientes = new HashMap<>();
            Map<Integer, Quarto> quartos = new LinkedHashMap<>();
            Map<Integer, CartaoMagnetico> cartoes = new HashMap<>();
            Map<Integer, List<ConsumoServico>> servicos = new LinkedHashMap<>();
            Map<Integer, List<ProdutoReserva>> produtos = new HashMap<>();
            List<Linha> linhas = new ArrayList<>();
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int id = rs.getInt("IdReserva");
                    // O mesmo cliente, quarto ou cartão em várias reservas fica o mesmo objeto.
                    Cliente cliente = clientes.get(rs.getInt("IdCliente"));
                    if (cliente == null) {
                        cliente = new Cliente(rs.getInt("IdCliente"), rs.getString("Nome"), rs.getString("Nif"),
                                rs.getString("Contacto"));
                        clientes.put(cliente.getId(), cliente);
                    }
                    Quarto quarto = quartos.get(rs.getInt("IdQuarto"));
                    if (quarto == null) {
                        quarto = QuartoDAOSQL.mapear(rs);
                        quartos.put(quarto.getId(), quarto);
                    }
                    CartaoMagnetico cartao = lerCartao(rs, cartoes);
                    servicos.put(id, new ArrayList<>());
                    produtos.put(id, new ArrayList<>());
                    linhas.add(new Linha(id, cliente, quarto, cartao, rs.getDate("DataEntrada").toLocalDate(),
                            rs.getDate("DataSaida").toLocalDate(), EstadoReserva.valueOf(rs.getString("Estado")),
                            SqlUtil.lerDataHora(rs, "DataCheckIn"), SqlUtil.lerDataHora(rs, "DataCheckOut"),
                            rs.getBigDecimal("PrecoBaseNoite"), rs.getBigDecimal("ValorVistaNoite"),
                            rs.getString("TicketEstacionamento"), rs.getBigDecimal("ValorTotal")));
                }
            }
            carregarServicos(conn, servicos);
            carregarProdutos(conn, produtos);
            QuartoDAOSQL.carregarEquipamentos(conn, quartos);
            QuartoDAOSQL.carregarProdutos(conn, quartos);

            List<Reserva> reservas = new ArrayList<>();
            for (Linha l : linhas) {
                // Reserva guardada antes de existirem as colunas de preço: usa os preços atuais do quarto.
                BigDecimal precoBase = l.precoBase() != null ? l.precoBase() : l.quarto().getPrecoBase();
                BigDecimal valorVista = l.valorVista() != null ? l.valorVista() : l.quarto().getSuplementoVista();
                Reserva reserva = new Reserva(l.id(), l.cliente(), l.quarto(), l.entrada(), l.saida(), precoBase,
                        valorVista, l.estado(), l.cartao(), l.checkIn(), l.checkOut(), servicos.get(l.id()),
                        produtos.get(l.id()));
                if (l.ticket() != null) {
                    reserva.recuperarEstacionamento(java.util.UUID.fromString(l.ticket()), l.total());
                }
                reservas.add(reserva);
            }
            return reservas;
        } catch (SQLException e) {
            throw new DAOException("Não foi possível consultar as reservas.", e);
        }
    }

    /** Lê os serviços e extras de todas as reservas, com o valor e a forma de cobrança guardados na criação. */
    private static void carregarServicos(Connection conn, Map<Integer, List<ConsumoServico>> porReserva)
            throws SQLException {
        SqlUtil.emLotes(porReserva.keySet(), (lote, marcas) -> {
            try (PreparedStatement ps = conn.prepareStatement(String.format(SQL_SERVICOS_DAS_RESERVAS, marcas))) {
                SqlUtil.preencherIds(ps, 1, lote);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        porReserva.get(rs.getInt("IdReserva")).add(new ConsumoServico(
                                ServicoDAOSQL.mapear(rs), rs.getInt("Quantidade"),
                                rs.getDate("Data").toLocalDate(), rs.getBigDecimal("ValorGuardado"),
                                TipoCobranca.valueOf(rs.getString("CobrancaGuardada"))));
                    }
                }
            }
        });
    }

    /** Lê os produtos do stock usados por todas as reservas. */
    private static void carregarProdutos(Connection conn, Map<Integer, List<ProdutoReserva>> porReserva)
            throws SQLException {
        SqlUtil.emLotes(porReserva.keySet(), (lote, marcas) -> {
            try (PreparedStatement ps = conn.prepareStatement(String.format(SQL_PRODUTOS_DAS_RESERVAS, marcas))) {
                SqlUtil.preencherIds(ps, 1, lote);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Artigo artigo = new Artigo(rs.getInt("IdArtigo"), rs.getString("Nome"),
                                rs.getString("Unidade"), rs.getInt("QuantidadeAtual"));
                        porReserva.get(rs.getInt("IdReserva")).add(new ProdutoReserva(artigo, rs.getInt("Quantidade")));
                    }
                }
            }
        });
    }

    /** O cartão da linha atual (ou {@code null} se a reserva não tem cartão), sem repetir o mesmo cartão. */
    private static CartaoMagnetico lerCartao(ResultSet rs, Map<Integer, CartaoMagnetico> lidos) throws SQLException {
        int idCartao = rs.getInt("IdCartao");
        if (rs.wasNull()) {
            return null;
        }
        CartaoMagnetico cartao = lidos.get(idCartao);
        if (cartao == null) {
            int dono = rs.getInt("CartaoDono");
            Integer idDono = rs.wasNull() ? null : dono;
            cartao = new CartaoMagnetico(idCartao, rs.getInt("CartaoNumero"), rs.getBoolean("CartaoMestre"),
                    rs.getBoolean("CartaoAtivo"), idDono);
            lidos.put(idCartao, cartao);
        }
        return cartao;
    }

    /** Uma reserva lida, à espera dos serviços e dos produtos (lidos a seguir, para todas de uma vez). */
    private record Linha(int id, Cliente cliente, Quarto quarto, CartaoMagnetico cartao, LocalDate entrada,
                         LocalDate saida, EstadoReserva estado, LocalDateTime checkIn, LocalDateTime checkOut,
                         BigDecimal precoBase, BigDecimal valorVista, String ticket, BigDecimal total) {
    }

    @Override
    public List<Reserva> listarPorEstados(List<EstadoReserva> estados, int pagina, int tamanhoPagina) {
        validarPaginacao(estados, pagina, tamanhoPagina);
        String marcas = String.join(", ", java.util.Collections.nCopies(estados.size(), "?"));
        String sql = SELECT + "WHERE r.Estado IN (" + marcas + ")" + ORDEM + " OFFSET ? ROWS FETCH NEXT ? ROWS ONLY";
        return listar(sql, ps -> {
            int indice = 1;
            for (EstadoReserva estado : estados) {
                ps.setString(indice, estado.name());
                indice++;
            }
            ps.setInt(indice, (pagina - 1) * tamanhoPagina);
            ps.setInt(indice + 1, tamanhoPagina);
        });
    }

    @Override
    public int contarPorEstados(List<EstadoReserva> estados) {
        validarPaginacao(estados, 1, 1);
        String marcas = String.join(", ", java.util.Collections.nCopies(estados.size(), "?"));
        String sql = "SELECT COUNT(*) FROM dbo.Reserva WHERE Estado IN (" + marcas + ")";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            int indice = 1;
            for (EstadoReserva estado : estados) {
                ps.setString(indice, estado.name());
                indice++;
            }
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
                return 0;
            }
        } catch (SQLException e) {
            throw new DAOException("Não foi possível contar as reservas.", e);
        }
    }

    // Não se usa estados.contains(null): numa lista criada com List.of(...) isso lança NullPointerException.
    private static boolean temEstadoNulo(List<EstadoReserva> estados) {
        for (EstadoReserva estado : estados) {
            if (estado == null) {
                return true;
            }
        }
        return false;
    }

    private void validarPaginacao(List<EstadoReserva> estados, int pagina, int tamanhoPagina) {
        if (estados == null || estados.isEmpty() || temEstadoNulo(estados)) {
            throw new IllegalArgumentException("Escolha um estado válido.");
        }
        if (pagina < 1 || tamanhoPagina < 1 || tamanhoPagina > 100
                || ((long) pagina - 1) * tamanhoPagina > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Paginação inválida.");
        }
    }

}
