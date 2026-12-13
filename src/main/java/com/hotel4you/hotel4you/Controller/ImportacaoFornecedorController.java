package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.DAOException;
import com.hotel4you.hotel4you.DAO.FornecedorDAO;
import com.hotel4you.hotel4you.DAO.ImportacaoDAO;
import com.hotel4you.hotel4you.Model.FicheiroXsd;
import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.ImportacaoFornecedor;
import com.hotel4you.hotel4you.Model.encomenda.EncomendaFornecedor;
import com.hotel4you.hotel4you.Model.encomenda.FornecedorEncomenda;
import com.hotel4you.hotel4you.Model.enums.FormatoFicheiro;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Utils.PastaImportacoes;
import com.hotel4you.hotel4you.Utils.XmlInvalidoException;
import com.hotel4you.hotel4you.Utils.XsdEmFaltaException;
import com.hotel4you.hotel4you.Utils.XsdInvalidoException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * Importação de ficheiros XML ou JSON e do XSD pelo próprio fornecedor (S5-02, S6-02, S6-03, S7-03).
 * <p>
 * O fornecedor entra com a sua conta (perfil Fornecedor) e só pode importar ficheiros seus: o código
 * do fornecedor no XML tem de ser o da sua ficha. Importa o XML e, a seguir, o XSD com que ele é validado
 * (ver {@link GestaoXsdController}); um XML inválido é recusado com a linha e o motivo de cada erro.
 * Um fornecedor não pode enviar duas vezes a mesma encomenda: o número da encomenda tem de ser novo
 * ({@link ImportacaoFornecedor#exigirEncomendaNova}). Se os valores do XML (IVA, totais) diferirem dos
 * calculados, a encomenda traz avisos ({@link EncomendaFornecedor#avisos()}) mas pode seguir.
 * Um ficheiro válido fica {@code PENDENTE} à espera de aprovação (ver {@link AprovacaoImportacoesController});
 * nada dá entrada em stock aqui.
 */
public class ImportacaoFornecedorController {

    private final ImportacaoDAO importacaoDAO;
    private final FornecedorDAO fornecedorDAO;
    private final GestaoXsdController gestaoXsd;
    private final Sessao sessao;
    private final PastaImportacoes pasta;

    /**
     * @param importacaoDAO onde os ficheiros importados são guardados
     * @param fornecedorDAO onde as fichas dos fornecedores são guardadas
     * @param gestaoXsd     guarda e fornece o XSD de cada fornecedor
     * @param sessao        sessão com o utilizador autenticado (tem de ser fornecedor)
     */
    public ImportacaoFornecedorController(ImportacaoDAO importacaoDAO, FornecedorDAO fornecedorDAO,
                                          GestaoXsdController gestaoXsd, Sessao sessao,
                                          PastaImportacoes pasta) {
        this.importacaoDAO = Objects.requireNonNull(importacaoDAO);
        this.fornecedorDAO = Objects.requireNonNull(fornecedorDAO);
        this.gestaoXsd = Objects.requireNonNull(gestaoXsd);
        this.sessao = Objects.requireNonNull(sessao);
        this.pasta = Objects.requireNonNull(pasta);
    }

    /**
     * @return a ficha do fornecedor a que pertence a conta com sessão iniciada
     * @throws SecurityException    se o utilizador não for fornecedor ou a conta não estiver ligada a nenhum fornecedor
     * @throws AcessoDadosException se não for possível ler
     */
    public Fornecedor obterFornecedorAtual() {
        Permissoes.exigirPerfil(sessao, "Apenas um fornecedor pode importar ficheiros.", Perfil.FORNECEDOR);
        int idConta = sessao.getUtilizadorAtual().orElseThrow().getId();
        try {
            return fornecedorDAO.procurarPorUtilizador(idConta).orElseThrow(() -> new SecurityException(
                    "A sua conta não está associada a nenhum fornecedor. Fale com o gestor."));
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    /**
     * Importa o XSD do fornecedor com sessão iniciada. Substitui o anterior e passa a validar os seus XML.
     *
     * @param ficheiro caminho do XSD escolhido
     * @return o ficheiro guardado
     * @throws XsdInvalidoException     se o ficheiro não for um XSD válido (a mensagem diz o motivo)
     * @throws IllegalArgumentException se o ficheiro não for indicado, estiver vazio ou não puder ser lido
     * @throws SecurityException        se o utilizador não for um fornecedor com ficha
     * @throws AcessoDadosException     se não for possível guardar
     */
    public FicheiroXsd importarXsd(Path ficheiro) {
        return gestaoXsd.importarXsd(obterFornecedorAtual(), ficheiro);
    }

    /**
     * @return o texto que diz qual é o XSD em uso do fornecedor com sessão iniciada
     * @throws SecurityException    se o utilizador não for um fornecedor com ficha
     * @throws AcessoDadosException se não for possível ler
     */
    public String descreverXsd() {
        return gestaoXsd.descreverXsd(obterFornecedorAtual());
    }

    /**
     * Valida um ficheiro XML ou JSON e confirma que é do fornecedor com sessão iniciada e que a encomenda
     * ainda não foi enviada, sem guardar nada.
     *
     * @param ficheiro caminho do XML ou JSON escolhido (o formato vem da extensão)
     * @return a encomenda lida do ficheiro (use {@link EncomendaFornecedor#avisos()} para os avisos de valores)
     * @throws XsdEmFaltaException      se o fornecedor ainda não importou o XSD
     * @throws XmlInvalidoException     se o ficheiro for inválido: o XML não cumprir o XSD ou o JSON estiver mal
     *                                  formado ou incompleto (traz o motivo de cada erro)
     * @throws IllegalArgumentException se o ficheiro não for indicado, não for XML nem JSON, não puder ser lido,
     *                                  for de outro fornecedor ou for de uma encomenda já enviada
     * @throws SecurityException        se o utilizador não for um fornecedor com ficha
     */
    public EncomendaFornecedor lerEncomenda(Path ficheiro) {
        Fornecedor fornecedor = obterFornecedorAtual();
        FormatoFicheiro formato = formatoDe(ficheiro);
        return lerEValidar(lerBytes(ficheiro), formato, fornecedor);
    }

    /**
     * Envia o ficheiro (XML ou JSON) ao hotel: valida-o, confirma que é do fornecedor e guarda-o, com o seu
     * formato, no estado pendente. Opcionalmente atualiza a ficha do fornecedor com os dados do ficheiro.
     *
     * @param ficheiro       caminho do XML ou JSON escolhido (o formato vem da extensão)
     * @param atualizarFicha {@code true} para atualizar o nome, a morada, o código postal e a cidade do
     *                       fornecedor com os dados do ficheiro
     * @return a importação guardada, no estado pendente
     * @throws XsdEmFaltaException      se o fornecedor ainda não importou o XSD
     * @throws XmlInvalidoException     se o ficheiro for inválido (nada é guardado)
     * @throws IllegalArgumentException se o ficheiro não for XML nem JSON, for de outro fornecedor, for de uma
     *                                  encomenda já enviada ou os dados não couberem na ficha
     * @throws SecurityException        se o utilizador não for um fornecedor com ficha
     * @throws AcessoDadosException     se não for possível guardar
     */
    public ImportacaoFornecedor enviar(Path ficheiro, boolean atualizarFicha) {
        Fornecedor fornecedor = obterFornecedorAtual();
        FormatoFicheiro formato = formatoDe(ficheiro);
        byte[] conteudo = lerBytes(ficheiro);
        EncomendaFornecedor encomenda = lerEValidar(conteudo, formato, fornecedor);
        if (atualizarFicha) {
            validarDadosDoXml(encomenda.fornecedor());
        }
        // Primeiro o ficheiro vai para a pasta; a base de dados guarda só o nome, o cabeçalho e as linhas.
        LocalDateTime agora = LocalDateTime.now();
        String nomeGuardado = guardarNaPasta(fornecedor, agora, formato, conteudo);
        ImportacaoFornecedor importacao = new ImportacaoFornecedor(fornecedor, nomeGuardado, formato,
                encomenda.numero(), agora);
        importacao.preencher(encomenda);
        try {
            importacaoDAO.inserir(importacao);
        } catch (DAOException e) {
            apagarDaPasta(nomeGuardado);
            throw new AcessoDadosException(e.getMessage(), e);
        }
        if (atualizarFicha) {
            atualizarFicha(fornecedor, encomenda.fornecedor());
        }
        return importacao;
    }

    /**
     * @return os ficheiros enviados pelo fornecedor com sessão iniciada, do mais recente para o mais antigo
     * @throws SecurityException    se o utilizador não for um fornecedor com ficha
     * @throws AcessoDadosException se não for possível ler
     */
    public List<ImportacaoFornecedor> listarMinhasImportacoes() {
        Fornecedor fornecedor = obterFornecedorAtual();
        try {
            return importacaoDAO.listarDoFornecedor(fornecedor.getId());
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
    }

    private EncomendaFornecedor lerEValidar(byte[] conteudo, FormatoFicheiro formato, Fornecedor fornecedor) {
        EncomendaFornecedor encomenda;
        try {
            encomenda = LeitoresEncomenda.para(formato, fornecedor, gestaoXsd).ler(conteudo);
        } catch (IOException e) {
            throw new IllegalArgumentException("Não foi possível ler o ficheiro: " + e.getMessage(), e);
        }
        encomenda.validarValores();
        FornecedorEncomenda doXml = encomenda.fornecedor();
        if (!fornecedor.getIdentificador().equalsIgnoreCase(doXml.identificador().trim())) {
            throw new IllegalArgumentException("Este ficheiro é do fornecedor '" + doXml.identificador()
                    + "' e a sua conta é do fornecedor '" + fornecedor.getIdentificador()
                    + "'. Só pode importar ficheiros seus.");
        }
        try {
            ImportacaoFornecedor.exigirEncomendaNova(encomenda.numero(),
                    importacaoDAO.listarDoFornecedor(fornecedor.getId()));
        } catch (DAOException e) {
            throw new AcessoDadosException(e.getMessage(), e);
        }
        return encomenda;
    }

    private String guardarNaPasta(Fornecedor fornecedor, LocalDateTime quando, FormatoFicheiro formato,
                                  byte[] conteudo) {
        try {
            return pasta.guardar(fornecedor.getNome(), quando, formato, conteudo);
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível guardar o ficheiro na pasta de importações: "
                    + e.getMessage(), e);
        }
    }

    /** A base de dados não aceitou a importação: o ficheiro não pode ficar na pasta. */
    private void apagarDaPasta(String nome) {
        try {
            pasta.apagar(nome);
        } catch (IOException e) {
            System.err.println("Não foi possível apagar o ficheiro " + nome + ": " + e.getMessage());
        }
    }

    private static void validarDadosDoXml(FornecedorEncomenda dados) {
        ValidacaoFornecedor.validar(dados.identificador(), dados.nome(),
                Fornecedor.juntarMorada(dados.morada1(), dados.morada2()), dados.codigoPostal(), dados.cidade());
    }

    private void atualizarFicha(Fornecedor fornecedor, FornecedorEncomenda dados) {
        try {
            fornecedor.atualizarDadosDe(dados);
            fornecedorDAO.atualizar(fornecedor);
        } catch (DAOException e) {
            throw new AcessoDadosException("O ficheiro foi enviado, mas não foi possível atualizar a ficha: "
                    + e.getMessage(), e);
        }
    }

    private static FormatoFicheiro formatoDe(Path ficheiro) {
        if (ficheiro == null) {
            throw new IllegalArgumentException("Escolha um ficheiro XML ou JSON.");
        }
        return FormatoFicheiro.deNomeFicheiro(ficheiro.getFileName().toString());
    }

    private static byte[] lerBytes(Path ficheiro) {
        try {
            return Files.readAllBytes(ficheiro);
        } catch (IOException e) {
            throw new IllegalArgumentException("Não foi possível ler o ficheiro '" + ficheiro.getFileName()
                    + "': " + e.getMessage(), e);
        }
    }
}
