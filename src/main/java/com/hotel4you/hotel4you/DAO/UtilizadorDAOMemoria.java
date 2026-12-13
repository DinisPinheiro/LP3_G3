package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.FuncionarioComCartao;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;

import java.util.ArrayList;
import java.util.HashMap;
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
    private final CartaoDAO cartoes;
    private int proximoId = 1;

    /** Cria o DAO sem cartões (a lista com cartões fica sem cartões). */
    public UtilizadorDAOMemoria() {
        this(null);
    }

    /**
     * @param cartoes DAO dos cartões, usado em {@link #listarComCartoes()}; pode ser {@code null}
     */
    public UtilizadorDAOMemoria(CartaoDAO cartoes) {
        this.cartoes = cartoes;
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
    public Optional<Utilizador> procurarAtivoPorUsername(String username) {
        return procurarPorUsername(username).filter(Utilizador::isAtivo);
    }

    @Override
    public List<FuncionarioComCartao> listarComCartoes() {
        Map<Integer, CartaoMagnetico> porDono = new HashMap<>();
        List<CartaoMagnetico> todos = cartoes == null ? List.of() : cartoes.listarTodos();
        for (CartaoMagnetico cartao : todos) {
            if (cartao.getIdUtilizador() != null) {
                porDono.put(cartao.getIdUtilizador(), cartao);
            }
        }
        CartaoMagnetico mestre1 = cartoes == null ? null : cartoes.procurarPorNumero(1).orElse(null);
        CartaoMagnetico mestre2 = cartoes == null ? null : cartoes.procurarPorNumero(2).orElse(null);
        List<FuncionarioComCartao> lista = new ArrayList<>();
        for (Utilizador utilizador : utilizadores.values()) {
            if (utilizador.getPerfil() == Perfil.GESTOR) {
                lista.add(new FuncionarioComCartao(utilizador, mestre1, mestre2));
            } else {
                lista.add(new FuncionarioComCartao(utilizador, porDono.get(utilizador.getId())));
            }
        }
        return lista;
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