package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.DAOException;
import com.hotel4you.hotel4you.DAO.ImportacaoDAO;
import com.hotel4you.hotel4you.Model.ImportacaoFornecedor;
import com.hotel4you.hotel4you.Model.ProdutoCoincidente;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.encomenda.EncomendaFornecedor;
import com.hotel4you.hotel4you.Model.enums.EstadoImportacao;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Utils.PastaImportacoes;
import com.hotel4you.hotel4you.Utils.XmlInvalidoException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Aprovação ou rejeição, pelo gestor ou rececionista, dos ficheiros importados pelos
 * fornecedores, em XML ou JSON (S5-03, S7-03).
 * <p>
 * Os ficheiros chegam {@code PENDENTE}. Só quando um ficheiro é aprovado é que o seu material dá
 * entrada em stock (através do {@link GestaoStockController}); um ficheiro rejeitado nunca dá entrada.
 * Um ficheiro já decidido não volta a mudar de estado. O fluxo é igual para os dois formatos: cada importação
 * guarda o seu {@link com.hotel4you.hotel4you.Model.enums.FormatoFicheiro} e é lida com o leitor desse formato.
 */
public class AprovacaoImportacoesController {

    private final ImportacaoDAO importacaoDAO;
    private final GestaoStockController gestaoStock;
    private final GestaoXsdController gestaoXsd;
    private final Sessao sessao;
    private final PastaImportacoes pasta;

    /**
     * @param importacaoDAO onde os ficheiros importados são guardados
     * @param gestaoStock   dá entrada em stock do material dos ficheiros aprovados
     * @param gestaoXsd     fornece o XSD em vigor
     * @param sessao        sessão com o utilizador autenticado (gestor ou rececionista)
     */
    public AprovacaoImportacoesController(ImportacaoDAO importacaoDAO, GestaoStockController gestaoStock,
                                          GestaoXsdController gestaoXsd, Sessao sessao,
                                          PastaImportacoes pasta) {
        this.importacaoDAO = Objects.requireNonNull(importacaoDAO);
        this.gestaoStock = Objects.requireNonNull(gestaoStock);
        this.gestaoXsd = Objects.requireNonNull(gestaoXsd);
        this.sessao = Objects.requireNonNull(sessao);
        this.pasta = Objects.requireNonNull(pasta);
    }

    /**
     * Lista os ficheiros importados.
     *
     * @param estado estado a listar (pendentes, aprovados ou rejeitados), ou {@code null} para todos
     * @return os ficheiros, do mais recente para o mais antigo
     * @throws SecurityException    se o utilizador não for gestor nem rececionista
     * @throws AcessoDadosException se não for possível ler
     */
    public List<ImportacaoFornecedor> listar(EstadoImportacao estado) {
        exigirDecisor();
        try {
            return importacaoDAO.listar(estado);
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    /**
     * Lê o conteúdo de um ficheiro importado, para o ver antes de decidir.
     *
     * @param idImportacao identificador da importação
     * @return a encomenda lida do ficheiro
     * @throws XmlInvalidoException     se o ficheiro já não for válido (o XML já não cumprir o XSD em vigor, por exemplo)
     * @throws IllegalArgumentException se a importação não existir
     * @throws SecurityException        se o utilizador não for gestor nem rececionista
     */
    public EncomendaFornecedor consultarEncomenda(int idImportacao) {
        exigirDecisor();
        return lerEncomenda(obter(idImportacao));
    }

    /**
     * Aprova um ficheiro pendente: o seu material dá entrada em stock e o ficheiro passa a aprovado.
     * Se a entrada em stock falhar (ficheiro que já não cumpre o XSD, unidades diferentes das do stock, ...)
     * nada é guardado e o ficheiro continua pendente.
     *
     * @param idImportacao identificador da importação
     * @throws IllegalStateException    se o ficheiro já foi aprovado ou rejeitado
     * @throws IllegalArgumentException se a importação não existir ou o material não puder dar entrada
     * @throws XmlInvalidoException     se o ficheiro já não for válido (o XML já não cumprir o XSD em vigor, por exemplo)
     * @throws SecurityException        se o utilizador não for gestor nem rececionista
     * @throws AcessoDadosException     se não for possível guardar
     */
    public void aprovar(int idImportacao) {
        aprovar(idImportacao, Map.of());
    }

    /**
     * Igual a {@link #aprovar(int)}, com as conversões de caixa para unidades que o gestor ou o
     * rececionista define para os produtos cujo ficheiro não as traz (S7-02).
     *
     * @param idImportacao identificador da importação
     * @param conversoes   unidades por caixa de cada produto, pela descrição do produto
     * @throws com.hotel4you.hotel4you.Model.ConversaoEmFaltaException se uma linha vier em caixas sem
     *                                  conversão; o ficheiro continua pendente
     * @throws IllegalStateException    se o ficheiro já foi aprovado ou rejeitado
     * @throws IllegalArgumentException se a importação não existir ou o material não puder dar entrada
     * @throws XmlInvalidoException     se o ficheiro já não for válido
     * @throws SecurityException        se o utilizador não for gestor nem rececionista
     * @throws AcessoDadosException     se não for possível guardar
     */
    public void aprovar(int idImportacao, Map<String, Integer> conversoes) {
        aprovar(idImportacao, conversoes, Map.of());
    }

    /**
     * Os produtos do ficheiro que ainda não existem em stock e vão ser criados ao aprovar (S8-05), para o
     * gestor ou o rececionista indicar se cada um é consumível.
     *
     * @param idImportacao identificador da importação
     * @return as descrições dos produtos novos, pela ordem do ficheiro (vazio se todos já existem)
     * @throws IllegalArgumentException se a importação não existir
     * @throws XmlInvalidoException     se o ficheiro já não for válido
     * @throws SecurityException        se o utilizador não for gestor nem rececionista
     * @throws AcessoDadosException     se não for possível ler
     */
    public List<String> consultarProdutosNovos(int idImportacao) {
        exigirDecisor();
        return gestaoStock.consultarProdutosNovos(lerEncomenda(obter(idImportacao)));
    }

    /**
     * Igual a {@link #aprovar(int, Map)}, com a indicação de que produtos novos são consumíveis (S8-05).
     * Um produto que já existe em stock mantém a indicação que tem.
     *
     * @param idImportacao identificador da importação
     * @param conversoes   unidades por caixa de cada produto, pela descrição do produto
     * @param consumiveis  para cada produto novo, pela descrição, {@code true} se é consumível
     * @throws com.hotel4you.hotel4you.Model.ConversaoEmFaltaException se uma linha vier em caixas sem
     *                                  conversão; o ficheiro continua pendente
     * @throws IllegalStateException    se o ficheiro já foi aprovado ou rejeitado
     * @throws IllegalArgumentException se a importação não existir ou o material não puder dar entrada
     * @throws XmlInvalidoException     se o ficheiro já não for válido
     * @throws SecurityException        se o utilizador não for gestor nem rececionista
     * @throws AcessoDadosException     se não for possível guardar
     */
    public void aprovar(int idImportacao, Map<String, Integer> conversoes, Map<String, Boolean> consumiveis) {
        aprovar(idImportacao, conversoes, consumiveis, Map.of());
    }

    /**
     * Os produtos do ficheiro que têm o mesmo nome de um produto que já está em stock, mas só de outros fornecedores
     * (S9-06). Nada é apagado nem substituído: o gestor ou o rececionista decide, para cada um, se é o mesmo
     * produto ou um produto diferente, e passa a decisão a {@link #aprovar(int, Map, Map, Map)}.
     *
     * @param idImportacao identificador da importação
     * @return os produtos coincidentes, pela ordem do ficheiro (vazio se não há nenhum)
     * @throws IllegalArgumentException se a importação não existir
     * @throws XmlInvalidoException     se o ficheiro já não for válido
     * @throws SecurityException        se o utilizador não for gestor nem rececionista
     * @throws AcessoDadosException     se não for possível ler
     */
    public List<ProdutoCoincidente> consultarProdutosCoincidentes(int idImportacao) {
        exigirDecisor();
        return gestaoStock.consultarProdutosCoincidentes(lerEncomenda(obter(idImportacao)));
    }

    /**
     * Igual a {@link #consultarProdutosNovos(int)}, tendo em conta a decisão sobre os produtos coincidentes (S9-06).
     *
     * @param idImportacao identificador da importação
     * @param mesmoProduto para cada produto coincidente, pela descrição, {@code true} se é o mesmo produto
     * @return as descrições dos produtos que vão ser criados, pela ordem do ficheiro
     * @throws IllegalArgumentException se a importação não existir
     * @throws XmlInvalidoException     se o ficheiro já não for válido
     * @throws SecurityException        se o utilizador não for gestor nem rececionista
     * @throws AcessoDadosException     se não for possível ler
     */
    public List<String> consultarProdutosNovos(int idImportacao, Map<String, Boolean> mesmoProduto) {
        exigirDecisor();
        return gestaoStock.consultarProdutosNovos(lerEncomenda(obter(idImportacao)), mesmoProduto);
    }

    /**
     * Igual a {@link #aprovar(int, Map, Map)}, com a decisão do gestor ou do rececionista sobre os produtos que
     * coincidem com os de outros fornecedores (S9-06): o mesmo produto (o produto mestre fica com a quantidade de
     * cada fornecedor) ou um produto diferente (fica à parte). Sem decisão, é o mesmo produto.
     *
     * @param idImportacao identificador da importação
     * @param conversoes   unidades por caixa de cada produto, pela descrição do produto
     * @param consumiveis  para cada produto novo, pela descrição, {@code true} se é consumível
     * @param mesmoProduto para cada produto coincidente, pela descrição, {@code true} se é o mesmo produto
     * @throws com.hotel4you.hotel4you.Model.ConversaoEmFaltaException se uma linha vier em caixas sem
     *                                  conversão; o ficheiro continua pendente
     * @throws IllegalStateException    se o ficheiro já foi aprovado ou rejeitado
     * @throws IllegalArgumentException se a importação não existir ou o material não puder dar entrada
     * @throws XmlInvalidoException     se o ficheiro já não for válido
     * @throws SecurityException        se o utilizador não for gestor nem rececionista
     * @throws AcessoDadosException     se não for possível guardar
     */
    public void aprovar(int idImportacao, Map<String, Integer> conversoes, Map<String, Boolean> consumiveis,
                        Map<String, Boolean> mesmoProduto) {
        Utilizador decisor = exigirDecisor();
        ImportacaoFornecedor importacao = obter(idImportacao);
        importacao.exigirPendente();
        gestaoStock.darEntrada(lerEncomenda(importacao), conversoes, consumiveis, mesmoProduto);
        importacao.aprovar(decisor, LocalDateTime.now());
        try {
            importacaoDAO.guardarDecisao(importacao);
        } catch (DAOException e) {
            throw new AcessoDadosException("O material deu entrada em stock, mas não foi possível registar a "
                    + "aprovação do ficheiro. Confirme o stock antes de tentar de novo. " + e.getMessage(), e);
        }
    }

    /**
     * Rejeita um ficheiro pendente. O material não dá entrada em stock.
     *
     * @param idImportacao identificador da importação
     * @throws IllegalStateException    se o ficheiro já foi aprovado ou rejeitado
     * @throws IllegalArgumentException se a importação não existir
     * @throws SecurityException        se o utilizador não for gestor nem rececionista
     * @throws AcessoDadosException     se não for possível guardar
     */
    public void rejeitar(int idImportacao) {
        Utilizador decisor = exigirDecisor();
        ImportacaoFornecedor importacao = obter(idImportacao);
        importacao.rejeitar(decisor, LocalDateTime.now());
        try {
            importacaoDAO.guardarDecisao(importacao);
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    private ImportacaoFornecedor obter(int idImportacao) {
        try {
            return importacaoDAO.procurarPorId(idImportacao)
                    .orElseThrow(() -> new IllegalArgumentException("O ficheiro selecionado não existe."));
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    private EncomendaFornecedor lerEncomenda(ImportacaoFornecedor importacao) {
        try {
            return LeitoresEncomenda.para(importacao.getFormato(), importacao.getFornecedor(), gestaoXsd)
                    .ler(lerConteudo(importacao));
        } catch (IOException e) {
            throw new IllegalArgumentException("Não foi possível ler o ficheiro '" + importacao.getNomeFicheiro()
                    + "': " + e.getMessage(), e);
        }
    }

    /** Copia o ficheiro original da importação para o sítio escolhido pelo utilizador. */
    public void descarregar(int idImportacao, Path destino) {
        exigirDecisor();
        Objects.requireNonNull(destino, "Escolha onde guardar o ficheiro.");
        byte[] conteudo = lerConteudo(obter(idImportacao));
        try {
            Files.write(destino, conteudo);
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível descarregar o ficheiro: " + e.getMessage(), e);
        }
    }

    /** Lê o ficheiro da pasta de importações; as importações antigas ainda o têm na base de dados. */
    private byte[] lerConteudo(ImportacaoFornecedor importacao) {
        try {
            if (pasta.existe(importacao.getNomeFicheiro())) {
                return pasta.ler(importacao.getNomeFicheiro());
            }
            byte[] antigo = importacaoDAO.lerConteudoAntigo(importacao.getId());
            if (antigo == null) {
                throw new IllegalArgumentException("O ficheiro '" + importacao.getNomeFicheiro()
                        + "' não está na pasta de importações (" + pasta.getPasta().toAbsolutePath() + ").");
            }
            return antigo;
        } catch (IOException e) {
            throw new IllegalArgumentException("Não foi possível ler o ficheiro '" + importacao.getNomeFicheiro()
                    + "': " + e.getMessage(), e);
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    private Utilizador exigirDecisor() {
        Permissoes.exigirPerfil(sessao, "Apenas o rececionista ou o gestor podem aprovar ou rejeitar ficheiros.",
                Perfil.RECECIONISTA, Perfil.GESTOR);
        return sessao.getUtilizadorAtual().orElseThrow();
    }
}
