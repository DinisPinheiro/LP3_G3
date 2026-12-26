package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.ImportacaoFornecedor;
import com.hotel4you.hotel4you.Model.MovimentoStock;
import com.hotel4you.hotel4you.Model.encomenda.EncomendaFornecedor;

import java.util.List;

/**
 * Acesso ao stock do hotel: artigos, fornecedores, encomendas e movimentos de stock.
 */
public interface StockDAO {

    /**
     * Regista as entradas de stock de um fornecedor sem guardar a encomenda (sem preços nem totais).
     *
     * @param fornecedor fornecedor que entregou o material
     * @param entradas   movimentos do tipo {@code ENTRADA}
     * @throws DAOException se não for possível guardar
     * @see #registarEntrada(Fornecedor, EncomendaFornecedor, List)
     */
    default void registarEntrada(Fornecedor fornecedor, List<MovimentoStock> entradas) {
        registarEntrada(fornecedor, null, entradas);
    }

    /**
     * Regista as entradas de stock de uma encomenda de um fornecedor, tudo ou nada: se alguma falhar,
     * nenhuma fica guardada.
     * <p>
     * O fornecedor é guardado se ainda não existir (o identificador é único). Cada artigo é procurado
     * pelo nome e criado se não existir; a sua quantidade soma a da entrada, passa a ter este fornecedor
     * como o último e fica com o preço unitário e a taxa desta linha. S9-06: a quantidade, o preço e a taxa
     * ficam também guardados por fornecedor ({@link Artigo#getStockPorFornecedor()}), por isso quando dois
     * fornecedores enviam o mesmo artigo o produto não é apagado nem substituído e a origem do stock não se perde. A encomenda é guardada com os totais
     * ({@link EncomendaFornecedor#totais()}) e cada linha com produto, quantidade, unidade (caixas e
     * unidades), preço unitário, taxa e total da linha. Os identificadores gerados são atribuídos ao
     * fornecedor e aos artigos recebidos.
     *
     * @param fornecedor fornecedor que entregou o material
     * @param encomenda  encomenda de onde vêm as entradas; {@code null} para entradas sem encomenda
     * @param entradas   movimentos do tipo {@code ENTRADA}, um por linha da encomenda e pela mesma ordem
     * @throws DAOException             se não for possível guardar
     * @throws IllegalArgumentException se houver encomenda e o número de entradas não for o das linhas
     */
    void registarEntrada(Fornecedor fornecedor, EncomendaFornecedor encomenda, List<MovimentoStock> entradas);

    /**
     * Dá entrada em stock do material de um ficheiro importado e guarda a aprovação do ficheiro, tudo ou
     * nada (S9-04): se o ficheiro já tiver sido aprovado ou rejeitado, o material não dá entrada.
     * <p>
     * A implementação SQL faz tudo numa só transação e não usa o {@code importacaoDAO}. Esta, por omissão
     * (DAO em memória dos testes), faz os dois passos seguidos.
     *
     * @param fornecedor    fornecedor da encomenda
     * @param encomenda     encomenda lida do ficheiro
     * @param entradas      movimentos do tipo {@code ENTRADA}, um por linha da encomenda
     * @param aprovada      o ficheiro, já aprovado no model (decisor e data)
     * @param importacaoDAO onde a decisão é guardada (só nos DAO sem transações)
     * @throws DAOException se não for possível guardar ou o ficheiro já não estiver pendente; nada fica gravado
     */
    default void registarEntradaAprovada(Fornecedor fornecedor, EncomendaFornecedor encomenda,
                                         List<MovimentoStock> entradas, ImportacaoFornecedor aprovada,
                                         ImportacaoDAO importacaoDAO) {
        registarEntrada(fornecedor, encomenda, entradas);
        importacaoDAO.guardarDecisao(aprovada);
    }

    /**
     * @return todos os artigos com o stock real, a quantidade em uso nas reservas com check-in
     *         (para o stock disponível; S7-01: o stock só baixa no check-in), se é consumível, o fornecedor e o último preço e taxa,
     *         e a quantidade de cada fornecedor (S9-06), ordenados por nome
     * @throws DAOException se não for possível ler
     */
    List<Artigo> listarArtigos();

    /**
     * Artigos que ainda têm stock disponível (stock real menos o que está em uso nas reservas com
     * check-in), ordenados por nome. S9-01: na base de dados o filtro é feito no {@code WHERE}.
     *
     * @return os artigos com stock disponível
     * @throws DAOException se não for possível ler
     */
    default List<Artigo> listarArtigosDisponiveis() {
        return listarArtigos().stream().filter(artigo -> artigo.getQuantidadeDisponivel() > 0).toList();
    }

    /**
     * @param id identificador do artigo
     * @return o artigo, com os mesmos dados que {@link #listarArtigos()}, se existir
     * @throws DAOException se não for possível ler
     */
    default java.util.Optional<Artigo> procurarArtigo(int id) {
        return listarArtigos().stream().filter(artigo -> artigo.getId() == id).findFirst();
    }

    /**
     * Regista saídas de stock (S6-04) e consumos no check-out (S6-05), tudo ou nada: cada movimento
     * desconta a quantidade ao stock real do artigo e fica guardado com a justificação, o utilizador e a
     * data/hora. Uma saída ({@code SAIDA}) nunca deixa o stock real negativo; um consumo
     * ({@code UTILIZACAO}) desconta no máximo o que existe. S9-06: o desconto sai primeiro dos fornecedores
     * com a entrada mais antiga. S9-08: uma devolução ({@code DEVOLUCAO}) só fica guardada no histórico, sem
     * mexer no stock real, e qualquer movimento pode ficar ligado a uma reserva.
     *
     * @param saidas movimentos do tipo {@code SAIDA}, {@code UTILIZACAO} ou {@code DEVOLUCAO}, com o artigo já guardado
     * @throws DAOException             se o stock real não chegar para uma saída ou não for possível guardar
     * @throws IllegalArgumentException se algum movimento for uma entrada
     */
    void registarSaidas(List<MovimentoStock> saidas);

    /**
     * @return o histórico de saídas de stock e de consumos no check-out, do mais recente para o mais antigo
     * @throws DAOException se não for possível ler
     */
    List<MovimentoStock> listarSaidas();

    /**
     * Histórico de movimentos de um produto (S9-08): entradas, saídas, consumos e devoluções.
     *
     * @param idArtigo identificador do produto
     * @return os movimentos só desse produto, do mais recente para o mais antigo, com a reserva e o quarto
     *         quando existem (vazio se o produto não tem movimentos ou não existe)
     * @throws DAOException se não for possível ler
     */
    List<MovimentoStock> listarMovimentos(int idArtigo);

    /** S10-02: só as entradas de um produto mestre, da mais antiga para a mais recente. */
    List<MovimentoStock> listarEntradas(int idArtigo);

    /** S10-02: só as saídas e os consumos de um produto mestre, do mais recente para o mais antigo. */
    List<MovimentoStock> listarSaidas(int idArtigo);

    /**
     * Indica se um artigo é consumível (gasta-se com o uso e no check-out não volta ao stock).
     *
     * @param idArtigo   identificador do artigo
     * @param consumivel {@code true} se for consumível
     * @throws DAOException se o artigo não existir ou não for possível guardar
     */
    void definirConsumivel(int idArtigo, boolean consumivel);

    /**
     * Guarda quantas unidades tem uma caixa do artigo (S7-02). Com {@code converterCaixas}, um artigo
     * ainda guardado em caixas passa para unidades: o stock, os produtos dos quartos, das configurações
     * de tipo de quarto, das reservas e dos serviços, e os movimentos são multiplicados pela conversão,
     * tudo ou nada.
     *
     * @param idArtigo         identificador do artigo
     * @param unidadesPorCaixa unidades numa caixa (pelo menos 1)
     * @param converterCaixas  {@code true} para converter um artigo que está em caixas
     * @throws DAOException se o artigo não existir (ou já não estiver em caixas) ou não for possível guardar
     */
    void guardarConversaoCaixa(int idArtigo, int unidadesPorCaixa, boolean converterCaixas);
}
