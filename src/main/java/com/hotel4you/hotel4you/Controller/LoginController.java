package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.DAOException;
import com.hotel4you.hotel4you.DAO.UtilizadorDAO;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Utils.Utils;

import java.util.Objects;
import java.util.Optional;

/**
 * Autentica utilizadores (login com username e palavra-chave).
 * <p>
 * É o único ponto por onde o LoginViewController acede ao {@link UtilizadorDAO}: a View
 * não conhece o DAO nem o hash das palavras-chave.
 */
public class LoginController {

    private final UtilizadorDAO utilizadorDAO;
    private final Sessao sessao;

    /**
     * @param utilizadorDAO DAO onde estão os utilizadores
     * @param sessao        sessão onde fica o utilizador autenticado
     */
    public LoginController(UtilizadorDAO utilizadorDAO, Sessao sessao) {
        this.utilizadorDAO = Objects.requireNonNull(utilizadorDAO);
        this.sessao = Objects.requireNonNull(sessao);
    }

    /**
     * Valida as credenciais. Se estiverem certas e o utilizador estiver ativo, inicia a sessão
     * associada ao seu perfil. A palavra-chave nunca é comparada em claro.
     *
     * @param username nome de utilizador ou, no caso de um fornecedor, o seu código (S10-04)
     * @param password palavra-chave introduzida
     * @return {@code true} se o login foi bem-sucedido; {@code false} se as credenciais forem inválidas
     * @throws AcessoDadosException se não for possível consultar os utilizadores
     */
    public boolean autenticar(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isEmpty()) {
            return false;
        }
        try {
            // S9-01: o filtro de ativos é feito na consulta (WHERE Ativo = 1).
            Optional<Utilizador> encontrado = utilizadorDAO.procurarAtivoPorUsername(username.trim())
                    .filter(u -> u.verificarPassword(password));
            if (encontrado.isEmpty()) {
                encontrado = utilizadorDAO.procurarAtivoPorCodigoFornecedor(username.trim())
                        .filter(u -> u.verificarPassword(password));
            }
            encontrado.ifPresent(sessao::iniciar);
            return encontrado.isPresent();
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    /**
     * O fornecedor com sessão iniciada altera a sua palavra-passe (S10-04). Só o hash é guardado.
     *
     * @param atual       palavra-passe atual
     * @param nova        palavra-passe nova
     * @param confirmacao repetição da palavra-passe nova
     * @throws IllegalArgumentException se a atual estiver errada, a nova for vazia ou não coincidir com a
     *                                  confirmação
     * @throws SecurityException        se quem chama não for um fornecedor com sessão iniciada
     * @throws AcessoDadosException     se não for possível guardar
     */
    public void alterarPalavraPasse(String atual, String nova, String confirmacao) {
        Permissoes.exigirPerfil(sessao, "Apenas o fornecedor pode alterar aqui a sua palavra-passe.",
                Perfil.FORNECEDOR);
        if (!Utils.estaPreenchido(nova)) {
            throw new IllegalArgumentException("Introduza a nova palavra-passe.");
        }
        if (!nova.equals(confirmacao)) {
            throw new IllegalArgumentException("A confirmação não coincide com a nova palavra-passe.");
        }
        int id = sessao.getUtilizadorAtual().orElseThrow().getId();
        try {
            // Lê-se de novo: se a gravação falhar, o utilizador da sessão fica como estava.
            Utilizador conta = utilizadorDAO.procurarPorId(id)
                    .orElseThrow(() -> new IllegalArgumentException("A conta já não existe."));
            if (!conta.verificarPassword(atual)) {
                throw new IllegalArgumentException("A palavra-passe atual está errada.");
            }
            conta.alterarPassword(nova);
            utilizadorDAO.atualizar(conta);
            sessao.iniciar(conta);
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    /** Termina a sessão do utilizador atual. */
    public void terminarSessao() {
        sessao.terminar();
    }
}
