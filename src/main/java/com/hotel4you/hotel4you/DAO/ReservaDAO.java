package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.enums.EstadoReserva;

import java.time.LocalDate;
import java.util.List;

/**
 * Acesso às reservas. O histórico não se perde: o DAO só apaga reservas que nunca tiveram
 * check-in ({@code Reserva.podeSerApagada()}). Quem tem permissão para apagar
 * ({@code Utilizador.podeApagarReservas()}) é verificado pelo Controller.
 * <p>
 * Persistem-se cliente, quarto, datas, estado, valor total, momentos de check-in/check-out,
 * o cartão magnético entregue no check-in, os preços em vigor na criação (preço base e vista)
 * e os serviços e produtos escolhidos, com a quantidade.
 */
public interface ReservaDAO extends DAO<Reserva> {

    /**
     * {@inheritDoc}
     * <p>
     * A verificação de disponibilidade e a gravação são feitas na mesma transação, para duas
     * reservas em simultâneo não ocuparem o mesmo quarto. Os serviços e os produtos da reserva
     * são guardados na mesma transação, que também confirma se o stock dos produtos chega.
     *
     * @throws DAOException se o cliente ou o quarto não estiverem guardados, se o quarto já tiver
     *                      uma reserva ativa nesse período, se não houver stock suficiente de um
     *                      produto ou se não for possível guardar
     */
    @Override
    Reserva inserir(Reserva reserva);

    /**
     * {@inheritDoc}
     * <p>
     * Atualiza estado, valor total e momentos de check-in/check-out (cliente, quarto e datas não mudam).
     * Numa reserva pendente ou com check-in também guarda os produtos do stock (S6-05), na mesma
     * transação; com check-in confirma ainda que o stock chega (S7-01: só aí o stock está em uso).
     *
     * @throws DAOException se a reserva não existir, se o stock de um produto não chegar ou se não for
     *                      possível guardar
     */
    @Override
    void atualizar(Reserva reserva);

    /**
     * Guarda o cancelamento de uma reserva numa só transação: o estado e o valor total, o cartão
     * desativado e, se tinha check-in, os consumíveis que saem do stock real. Os não consumíveis voltam ao
     * stock disponível porque a reserva deixa de estar em check-in, e o quarto fica livre porque deixa de
     * estar ativa. Se algum passo falhar, nada fica guardado.
     *
     * @param reserva        reserva já cancelada no model
     * @param estadoAnterior estado que a reserva tinha antes de ser cancelada
     * @param consumos       movimentos de utilização dos consumíveis (vazio se não houver)
     * @throws DAOException se a reserva não existir, se o estado guardado já não for o anterior ou se não
     *                      for possível guardar
     */
    void cancelar(Reserva reserva, EstadoReserva estadoAnterior, List<MovimentoStock> consumos);

    /**
     * Igual a {@link #cancelar(Reserva, EstadoReserva, List)}, mas corre uma ação antes de confirmar (S10-11:
     * inutilizar o ticket na API, que não se pode desfazer). Ver {@link #remover(int, Runnable)}.
     *
     * @param reserva          reserva já cancelada no model
     * @param estadoAnterior   estado antes do cancelamento
     * @param consumos         saídas de stock dos consumíveis (pode ser vazia)
     * @param antesDeConfirmar ação a correr; se lançar uma exceção, nada fica gravado
     * @throws DAOException se não for possível guardar; a ação não chega a correr
     */
    default void cancelar(Reserva reserva, EstadoReserva estadoAnterior, List<MovimentoStock> consumos,
                          Runnable antesDeConfirmar) {
        antesDeConfirmar.run();
        cancelar(reserva, estadoAnterior, consumos);
    }

    /**
     * Atualiza os serviços e o valor total de uma reserva com check-in. Também guarda os produtos do
     * stock da reserva, porque os serviços ligados ao stock (ex.: bebidas) mudam esses produtos (S7-01),
     * e confirma que o stock chega.
     *
     * @param reserva reserva com os serviços atualizados
     */
    void atualizarServicos(Reserva reserva);

    /**
     * {@inheritDoc}
     * <p>
     * Regra de negócio validada aqui (e não no Controller): só se apaga uma reserva que nunca
     * teve check-in, ou seja, enquanto {@code Reserva.podeSerApagada()} for verdadeiro.
     * Uma reserva com check-in (ou já com check-out) fica guardada no histórico.
     * Os serviços e os produtos da reserva são apagados com ela.
     *
     * @throws DAOException se a reserva não existir, se já teve check-in ou se não for possível apagar
     */
    @Override
    void remover(int id);

    /**
     * Igual a {@link #remover(int)}, mas corre uma ação antes de confirmar (S10-11: eliminar o ticket de
     * estacionamento na API, que não se pode desfazer). Se a ação falhar, a reserva não é apagada; se a
     * reserva não puder ser apagada, a ação não chega a correr.
     * <p>
     * A implementação SQL corre a ação dentro da transação, depois de apagar e antes do commit. Esta, por
     * omissão (DAO em memória dos testes), corre-a antes de apagar.
     *
     * @param id                 identificador da reserva
     * @param antesDeConfirmar   ação a correr; se lançar uma exceção, nada é apagado
     * @throws DAOException se a reserva não existir, se já teve check-in ou se não for possível apagar
     */
    default void remover(int id, Runnable antesDeConfirmar) {
        antesDeConfirmar.run();
        remover(id);
    }

    /**
     * Guarda o check-in (S9-04): o cartão novo (ainda sem id) e a reserva já com o check-in feito no
     * model (estado, data, cartão e produtos em uso). Ou fica tudo gravado ou nada.
     * <p>
     * A implementação SQL faz tudo numa só transação e não usa o {@code cartaoDAO}. Esta, por omissão
     * (DAO em memória dos testes), guarda o cartão com o {@code cartaoDAO} e apaga-o se a reserva falhar.
     *
     * @param reserva   reserva com o check-in feito no model
     * @param cartaoDAO onde o cartão é guardado (só nos DAO sem transações)
     * @throws DAOException se não for possível guardar; nada fica gravado
     */
    default void registarCheckIn(Reserva reserva, CartaoDAO cartaoDAO) {
        CartaoMagnetico guardado = cartaoDAO.inserir(reserva.getCartao());
        try {
            atualizar(reserva);
        } catch (RuntimeException e) {
            try {
                cartaoDAO.remover(guardado.getId());
            } catch (RuntimeException limpeza) {
                e.addSuppressed(limpeza);   // o erro a mostrar é o original
            }
            throw e;
        }
    }

    /**
     * Guarda o check-out (S9-04): o cartão desativado, a reserva e as saídas de stock dos consumíveis
     * gastos. Ou fica tudo gravado ou nada.
     * <p>
     * A implementação SQL faz tudo numa só transação e não usa o {@code cartaoDAO} nem o {@code stockDAO}.
     * Esta, por omissão (DAO em memória dos testes), grava as três partes seguidas.
     *
     * @param reserva   reserva com o check-out feito no model
     * @param consumos  saídas de stock dos consumíveis (pode ser vazia)
     * @param cartaoDAO onde o cartão é atualizado (só nos DAO sem transações)
     * @param stockDAO  onde as saídas são registadas (só nos DAO sem transações); pode ser null sem consumos
     * @throws DAOException se não for possível guardar; nada fica gravado
     */
    default void registarCheckOut(Reserva reserva, List<MovimentoStock> consumos, CartaoDAO cartaoDAO,
                                  StockDAO stockDAO) {
        if (reserva.getCartao() != null) {
            cartaoDAO.atualizar(reserva.getCartao());
        }
        atualizar(reserva);
        if (!consumos.isEmpty()) {
            stockDAO.registarSaidas(consumos);
        }
    }

    /**
     * Igual a {@link #registarCheckOut(Reserva, List, CartaoDAO, StockDAO)}, mas corre uma ação antes de
     * confirmar (S10-11: inutilizar o ticket na API). Ver {@link #remover(int, Runnable)}.
     *
     * @param reserva          reserva com o check-out feito no model
     * @param consumos         saídas de stock dos consumíveis (pode ser vazia)
     * @param cartaoDAO        onde o cartão é atualizado (só nos DAO sem transações)
     * @param stockDAO         onde as saídas são registadas (só nos DAO sem transações)
     * @param antesDeConfirmar ação a correr; se lançar uma exceção, nada fica gravado
     * @throws DAOException se não for possível guardar; a ação não chega a correr
     */
    default void registarCheckOut(Reserva reserva, List<MovimentoStock> consumos, CartaoDAO cartaoDAO,
                                  StockDAO stockDAO, Runnable antesDeConfirmar) {
        antesDeConfirmar.run();
        registarCheckOut(reserva, consumos, cartaoDAO, stockDAO);
    }

    /**
     * @param idCliente identificador do cliente
     * @return reservas do cliente, da mais recente para a mais antiga
     * @throws DAOException se não for possível ler
     */
    List<Reserva> listarPorCliente(int idCliente);

    /**
     * Pesquisa reservas pelo nome do cliente (parte do nome, sem distinguir maiúsculas), pelo número do
     * quarto (parte do número) ou pelo número da reserva (S9-01: o filtro é feito na base de dados).
     *
     * @param texto texto a procurar; vazio ou nulo devolve todas
     * @return as reservas encontradas, da mais recente para a mais antiga
     * @throws DAOException se não for possível ler
     */
    List<Reserva> pesquisar(String texto);

    /**
     * @param idQuarto    identificador do quarto
     * @param dataEntrada primeira noite
     * @param dataSaida   dia de saída
     * @return {@code true} se o quarto tem uma reserva ativa (pendente ou com check-in) que se sobreponha ao período
     * @throws DAOException se não for possível ler
     */
    boolean existeSobreposicao(int idQuarto, LocalDate dataEntrada, LocalDate dataSaida);

    /**
     * Igual a {@link #existeSobreposicao(int, LocalDate, LocalDate)}, mas sem contar com uma reserva
     * (a que está a ser editada).
     *
     * @param idQuarto          identificador do quarto
     * @param dataEntrada       primeira noite
     * @param dataSaida         dia de saída
     * @param idReservaIgnorada reserva que não conta como ocupação
     * @return {@code true} se outra reserva ativa se sobrepõe ao período
     * @throws DAOException se não for possível ler
     */
    boolean existeSobreposicao(int idQuarto, LocalDate dataEntrada, LocalDate dataSaida, int idReservaIgnorada);

    /**
     * Guarda as novas datas de uma reserva ativa e o novo valor total. A verificação de disponibilidade e a
     * gravação são feitas na mesma transação.
     *
     * @param reserva reserva com as datas já alteradas
     * @throws DAOException se a reserva não existir, não estiver ativa, se o quarto já tiver outra reserva
     *                      ativa nesse período ou se não for possível guardar
     */
    void atualizarDatas(Reserva reserva);

    // Consulta paginada das reservas nos estados escolhidos.
    List<Reserva> listarPorEstados(List<com.hotel4you.hotel4you.Model.enums.EstadoReserva> estados, int pagina, int tamanhoPagina);
    // Número de reservas nos estados escolhidos.
    int contarPorEstados(List<com.hotel4you.hotel4you.Model.enums.EstadoReserva> estados);

}
