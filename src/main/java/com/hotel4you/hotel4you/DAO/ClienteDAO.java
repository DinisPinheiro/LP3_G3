package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Pagina;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Acesso aos clientes guardados. O documento de identificação do cliente ({@link Cliente#getDocumento()})
 * é o NIF e é único: não podem existir dois clientes com o mesmo.
 */
public interface ClienteDAO extends DAO<Cliente> {

    /**
     * {@inheritDoc}
     *
     * @throws DAOException se já existir um cliente com o mesmo NIF/documento, ou se não for possível guardar
     */
    @Override
    Cliente inserir(Cliente cliente);

    /**
     * @param documento NIF/documento de identificação
     * @return o cliente, ou vazio se não existir
     * @throws DAOException se não for possível ler
     */
    Optional<Cliente> procurarPorDocumento(String documento);

    /**
     * Uma página de clientes por ordem alfabética do nome, só os que correspondem à pesquisa (parte do
     * nome ou do NIF/documento, sem distinguir maiúsculas). A implementação por omissão filtra em
     * memória; os DAO sobre bases de dados devem fazer a paginação na própria consulta.
     *
     * @param pesquisa texto a procurar; vazio ou nulo devolve todos
     * @param pagina   número da página, a começar em 0
     * @param tamanho  máximo de clientes por página (pelo menos 1)
     * @return os clientes da página (vazia se a página não existir)
     * @throws IllegalArgumentException se a página for negativa ou o tamanho for inferior a 1
     * @throws DAOException             se não for possível ler
     */
    default List<Cliente> listarPagina(String pesquisa, int pagina, int tamanho) {
        if (pagina < 0 || tamanho < 1) {
            throw new IllegalArgumentException("Página inválida.");
        }
        return listarTodos().stream()
                .filter(cliente -> corresponde(cliente, pesquisa))
                .sorted(Comparator.comparing(Cliente::getNome, String.CASE_INSENSITIVE_ORDER)
                        .thenComparingInt(Cliente::getId))
                .skip((long) pagina * tamanho)
                .limit(tamanho)
                .toList();
    }

    /**
     * @param pesquisa texto a procurar (como em {@link #listarPagina}); vazio ou nulo conta todos
     * @return quantos clientes correspondem à pesquisa
     * @throws DAOException se não for possível ler
     */
    default int contar(String pesquisa) {
        return (int) listarTodos().stream().filter(cliente -> corresponde(cliente, pesquisa)).count();
    }

    /**
     * Pesquisa clientes por parte do nome ou do NIF/documento, por ordem alfabética do nome. S9-01: os
     * DAO sobre bases de dados fazem o filtro no {@code WHERE} da consulta.
     *
     * @param pesquisa texto a procurar; vazio ou nulo devolve todos
     * @return os clientes que correspondem à pesquisa
     * @throws DAOException se não for possível ler
     */
    default List<Cliente> pesquisar(String pesquisa) {
        return listarTodos().stream()
                .filter(cliente -> corresponde(cliente, pesquisa))
                .sorted(Comparator.comparing(Cliente::getNome, String.CASE_INSENSITIVE_ORDER)
                        .thenComparingInt(Cliente::getId))
                .toList();
    }

    /**
     * Conta os clientes da pesquisa e lê a página pedida, de uma só vez (S7-05). Se a página pedida já
     * não existir (por exemplo, a pesquisa ficou com menos resultados), devolve a última. Os DAO sobre
     * bases de dados fazem a contagem e a página na mesma ligação, para poupar uma ida ao servidor.
     *
     * @param pesquisa texto a procurar; vazio ou nulo devolve todos
     * @param pagina   número da página pedida, a começar em 0
     * @param tamanho  máximo de clientes por página (pelo menos 1)
     * @return a página, com o total de clientes da pesquisa
     * @throws DAOException se não for possível ler
     */
    default Pagina<Cliente> lerPagina(String pesquisa, int pagina, int tamanho) {
        int total = contar(pesquisa);
        int numero = numeroValido(pagina, tamanho, total);
        List<Cliente> clientes = total == 0 ? List.of() : listarPagina(pesquisa, numero, tamanho);
        return new Pagina<>(clientes, numero, tamanho, total);
    }

    /**
     * @param pagina  página pedida
     * @param tamanho clientes por página
     * @param total   clientes que existem
     * @return a página pedida, limitada entre a primeira e a última que existem
     */
    static int numeroValido(int pagina, int tamanho, int total) {
        int ultima = Math.max(1, (total + tamanho - 1) / tamanho) - 1;
        return Math.min(Math.max(pagina, 0), ultima);
    }

    private static boolean corresponde(Cliente cliente, String pesquisa) {
        if (pesquisa == null || pesquisa.isBlank()) {
            return true;
        }
        String nome = pesquisa.trim().toLowerCase(Locale.ROOT);
        String documento = pesquisa.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
        return cliente.getNome().toLowerCase(Locale.ROOT).contains(nome)
                || cliente.getDocumento().toLowerCase(Locale.ROOT).contains(documento);
    }
}
