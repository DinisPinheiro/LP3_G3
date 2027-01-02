package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.FuncionarioComCartao;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Implementação <b>temporária</b> de {@link UtilizadorDAO} que guarda os dados em memória.
 * <p>
 * Existe para a aplicação arrancar e o login funcionar antes de a ligação ao SQL Server (S2-04)
 * estar pronta, e para os testes unitários. Quando existir o DAO SQL, só é preciso trocar a
 * instância criada no {@code Main}.
 */
public class UtilizadorDAOMemoria implements UtilizadorDAO {

    private final Map<Integer, Utilizador> utilizadores = new LinkedHashMap<>();
    private int proximoId = 1;

    /** Onde estão os cartões; {@code null} se o teste não usa cartões. */
    private final CartaoDAO cartaoDAO;

    /** Onde estão os fornecedores; {@code null} se o teste não usa o login por código. */
    private FornecedorDAO fornecedorDAO;

    /** Liga os fornecedores, para o login por código (S10-04). */
    public void ligarFornecedores(FornecedorDAO fornecedores) {
        this.fornecedorDAO = fornecedores;
    }

    @Override
    public Optional<Utilizador> procurarAtivoPorCodigoFornecedor(String codigo) {
        if (fornecedorDAO == null) {
            return Optional.empty();
        }
        return fornecedorDAO.procurarPorIdentificador(codigo)
                .flatMap(f -> procurarPorId(f.getIdUtilizador()))
                .filter(Utilizador::isAtivo);
    }

    public UtilizadorDAOMemoria() {
        this(null);
    }

    public UtilizadorDAOMemoria(CartaoDAO cartaoDAO) {
        this.cartaoDAO = cartaoDAO;
    }

    @Override
    public Optional<Utilizador> procurarAtivoPorUsername(String username) {
        Optional<Utilizador> utilizador = procurarPorUsername(username);
        if (utilizador.isPresent() && utilizador.get().isAtivo()) {
            return utilizador;
        }
        return Optional.empty();
    }

    /** Os gestores partilham os cartões 1 e 2; os outros têm o seu próprio cartão (ou nenhum). */
    @Override
    public List<FuncionarioComCartao> listarComCartoes() {
        List<FuncionarioComCartao> lista = new ArrayList<>();
        for (Utilizador utilizador : utilizadores.values()) {
            CartaoMagnetico cartao = null;
            CartaoMagnetico segundo = null;
            if (cartaoDAO != null) {
                for (CartaoMagnetico c : cartaoDAO.listarTodos()) {
                    if (utilizador.getPerfil() == Perfil.GESTOR) {
                        if (c.getNumero() == 1) {
                            cartao = c;
                        } else if (c.getNumero() == 2) {
                            segundo = c;
                        }
                    } else if (c.isDeFuncionario() && c.getIdUtilizador() == utilizador.getId()) {
                        cartao = c;
                    }
                }
            }
            lista.add(new FuncionarioComCartao(utilizador, cartao, segundo));
        }
        return lista;
    }

    @Override
    public Utilizador inserir(Utilizador utilizador) {
        if (procurarPorUsername(utilizador.getUsername()).isPresent()) {
            throw new DAOException("Já existe um utilizador com o username '" + utilizador.getUsername() + "'.");
        }
        utilizador.setId(proximoId++);
        utilizadores.put(utilizador.getId(), utilizador);
        return utilizador;
    }

    @Override
    public void atualizar(Utilizador utilizador) {
        if (!utilizadores.containsKey(utilizador.getId())) {
            throw new DAOException("O utilizador com id " + utilizador.getId() + " não existe.");
        }
        utilizadores.put(utilizador.getId(), utilizador);
    }

    @Override
    public void remover(int id) {
        if (utilizadores.remove(id) == null) {
            throw new DAOException("O utilizador com id " + id + " não existe.");
        }
    }

    @Override
    public Optional<Utilizador> procurarPorId(int id) {
        return Optional.ofNullable(utilizadores.get(id));
    }

    @Override
    public List<Utilizador> listarTodos() {
        return new ArrayList<>(utilizadores.values());
    }

    @Override
    public Optional<Utilizador> procurarPorUsername(String username) {
        if (username == null) {
            return Optional.empty();
        }
        return utilizadores.values().stream()
                .filter(u -> u.getUsername().equalsIgnoreCase(username.trim()))
                .findFirst();
    }
}