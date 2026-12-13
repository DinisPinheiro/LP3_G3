package com.hotel4you.hotel4you;

import com.hotel4you.hotel4you.Controller.*;
import com.hotel4you.hotel4you.DAO.*;
import com.hotel4you.hotel4you.DAO.db.DBConnection;
import com.hotel4you.hotel4you.Utils.Navegador;
import com.hotel4you.hotel4you.Utils.PastaImportacoes;
import com.hotel4you.hotel4you.Utils.SegundoPlano;
import com.hotel4you.hotel4you.View.*;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

public class Main extends Application {

    @Override
    public void start(Stage stage) {

        // Qualquer erro que nenhum ecrã tratou aparece numa janela, em vez de a aplicação parecer parada (S6-01).
        Thread.setDefaultUncaughtExceptionHandler((thread, erro) -> mostrarErroNaoTratado(erro));

        // ---- 1. DAO (acesso à base de dados) ------------------

        UtilizadorDAO utilizadorDAO = new UtilizadorDAOSQL();

        ClienteDAO clienteDAO = new ClienteDAOSQL();

        QuartoDAO quartoDAO = new QuartoDAOSQL();

        EquipamentoDAO equipamentoDAO = new EquipamentoDAOSQL();

        // Preço base e equipamentos por tipo de quarto, herdados pelos quartos (S6-09)
        ConfiguracaoTipoQuartoDAO configuracaoTipoQuartoDAO = new ConfiguracaoTipoQuartoDAOSQL();

        SuplementoVistaDAO suplementoVistaDAO =
                new SuplementoVistaDAOSQL();

        ServicoDAO servicoDAO = new ServicoDAOSQL();

        CartaoDAO cartaoDAO = new CartaoDAOSQL();

        // Lê o cliente, o quarto e o cartão de cada reserva na mesma ligação (S6-01).
        ReservaDAO reservaDAO = new ReservaDAOSQL();

        // DAO das passagens de cartões
        PassagemDAO passagemDAO = new PassagemDAOSQL();

        StockDAO stockDAO = new StockDAOSQL();

        // Sugestões e queixas dos clientes (S8-02)
        SugestaoQueixaDAO sugestaoQueixaDAO = new SugestaoQueixaDAOSQL();

        FornecedorDAO fornecedorDAO = new FornecedorDAOSQL();

        ImportacaoDAO importacaoDAO = new ImportacaoDAOSQL();

        XsdDAO xsdDAO = new XsdDAOSQL();

        Sessao sessao = new Sessao();


        // ---- 2. Controllers (regras de negócio) ---------------

        // Utilizadores e menu
        LoginController loginController =
                new LoginController(utilizadorDAO, sessao);

        MenuController menuController = new MenuController();

        GestaoFuncionariosController gestaoFuncionariosController =
                new GestaoFuncionariosController(
                        utilizadorDAO,
                        cartaoDAO,
                        sessao
                );


        // Clientes
        GestaoClientesController gestaoClientesController =
                new GestaoClientesController(
                        clienteDAO,
                        sessao
                );


        // Quartos, vistas e serviços
        GestaoQuartosController gestaoQuartosController =
                new GestaoQuartosController(
                        quartoDAO,
                        equipamentoDAO,
                        suplementoVistaDAO,
                        stockDAO,
                        configuracaoTipoQuartoDAO,
                        sessao
                );

        GestaoVistasController gestaoVistasController =
                new GestaoVistasController(
                        suplementoVistaDAO,
                        sessao
                );

        GestaoServicosController gestaoServicosController =
                new GestaoServicosController(
                        servicoDAO,
                        stockDAO,
                        passagemDAO,
                        sessao
                );

        // Locais do hotel onde se pica o cartão (o campo de padel, por exemplo)
        GestaoLocaisController gestaoLocaisController =
                new GestaoLocaisController(
                        passagemDAO,
                        servicoDAO,
                        sessao
                );


        // Reservas
        GestaoReservasController gestaoReservasController =
                new GestaoReservasController(
                        reservaDAO,
                        clienteDAO,
                        quartoDAO,
                        servicoDAO,
                        stockDAO,
                        sessao
                );


        // Edição e detalhes de reservas
        EdicaoReservaController edicaoReservaController =
                new EdicaoReservaController(
                        reservaDAO,
                        servicoDAO,
                        stockDAO,
                        sessao
                );


        // Check-in e check-out
        CheckInCheckOutController checkInCheckOutController =
                new CheckInCheckOutController(
                        reservaDAO,
                        cartaoDAO,
                        stockDAO,
                        sessao
                );


        // Picagem de cartão e registo de acessos
        PassagemController passagemController =
                new PassagemController(
                        passagemDAO,
                        cartaoDAO,
                        reservaDAO,
                        quartoDAO,
                        utilizadorDAO,
                        sessao
                );

        // Sugestões e queixas dos clientes (S8-02)
        SugestoesQueixasController sugestoesQueixasController =
                new SugestoesQueixasController(
                        sugestaoQueixaDAO,
                        clienteDAO,
                        reservaDAO,
                        sessao
                );

        // Stock
        GestaoStockController gestaoStockController =
                new GestaoStockController(
                        stockDAO,
                        sessao
                );


        // Fornecedores, XSD e aprovação das entregas
        GestaoFornecedoresController gestaoFornecedoresController =
                new GestaoFornecedoresController(
                        fornecedorDAO,
                        utilizadorDAO,
                        sessao
                );

        GestaoXsdController gestaoXsdController =
                new GestaoXsdController(
                        xsdDAO,
                        sessao
                );

        PastaImportacoes pastaImportacoes = PastaImportacoes.predefinida();

        ImportacaoFornecedorController importacaoFornecedorController =
                new ImportacaoFornecedorController(
                        importacaoDAO,
                        fornecedorDAO,
                        gestaoXsdController,
                        sessao,
                        pastaImportacoes
                );

        AprovacaoImportacoesController aprovacaoImportacoesController =
                new AprovacaoImportacoesController(
                        importacaoDAO,
                        gestaoStockController,
                        gestaoXsdController,
                        sessao,
                        pastaImportacoes
                );


        // ---- 3. ViewControllers (ecrãs) -----------------------

        Navegador.iniciar(stage, tipo -> {

            // Utilizadores e menu
            if (tipo == LoginViewController.class) {

                return new LoginViewController(
                        loginController
                );
            }

            if (tipo == MenuPrincipalViewController.class) {

                return new MenuPrincipalViewController(
                        sessao,
                        menuController
                );
            }

            if (tipo == GestaoFuncionariosViewController.class) {

                return new GestaoFuncionariosViewController(
                        gestaoFuncionariosController
                );
            }


            // Clientes
            if (tipo == GestaoClientesViewController.class) {

                return new GestaoClientesViewController(
                        gestaoClientesController
                );
            }


            // Quartos, vistas e serviços
            if (tipo == GestaoQuartosViewController.class) {

                return new GestaoQuartosViewController(
                        gestaoQuartosController
                );
            }

            if (tipo == ConfiguracaoTipoQuartoViewController.class) {

                return new ConfiguracaoTipoQuartoViewController(
                        gestaoQuartosController
                );
            }

            if (tipo == RegistoSugestaoViewController.class) {

                return new RegistoSugestaoViewController(
                        sugestoesQueixasController
                );
            }

            if (tipo == ConsultaSugestoesViewController.class) {

                return new ConsultaSugestoesViewController(
                        sugestoesQueixasController
                );
            }

            if (tipo == GestaoVistasViewController.class) {

                return new GestaoVistasViewController(
                        gestaoVistasController
                );
            }

            if (tipo == GestaoServicosViewController.class) {

                return new GestaoServicosViewController(
                        gestaoServicosController
                );
            }

            if (tipo == GestaoLocaisViewController.class) {

                return new GestaoLocaisViewController(
                        gestaoLocaisController
                );
            }


            // Reservas
            if (tipo == GestaoReservasViewController.class) {

                return new GestaoReservasViewController(
                        gestaoReservasController,
                        gestaoClientesController
                );
            }


            // Editar e consultar reservas
            if (tipo == EdicaoReservaViewController.class) {

                return new EdicaoReservaViewController(
                        edicaoReservaController
                );
            }

            if (tipo == ReservasAtivasViewController.class) {

                return new ReservasAtivasViewController(
                        gestaoReservasController
                );
            }

            if (tipo == HistoricoReservasViewController.class) {

                return new HistoricoReservasViewController(
                        gestaoReservasController
                );
            }


            // Consultar disponibilidade
            if (tipo == ConsultaDisponibilidadeViewController.class) {

                return new ConsultaDisponibilidadeViewController(
                        gestaoReservasController
                );
            }


            // Cancelar e apagar reservas
            if (tipo == GestaoCancelamentoReservasViewController.class) {

                return new GestaoCancelamentoReservasViewController(
                        gestaoReservasController
                );
            }


            // Check-in e check-out
            if (tipo == CheckInCheckOutViewController.class) {

                return new CheckInCheckOutViewController(
                        checkInCheckOutController,
                        gestaoReservasController
                );
            }


            // Picagem de cartão
            if (tipo == PicagemCartaoViewController.class) {

                return new PicagemCartaoViewController(
                        passagemController
                );
            }


            // Consulta de passagens por cartão e quarto
            if (tipo == ConsultaPassagensViewController.class) {

                return new ConsultaPassagensViewController(
                        passagemController
                );
            }


            // Stock
            if (tipo == ConsultaStockViewController.class) {

                return new ConsultaStockViewController(
                        gestaoStockController
                );
            }

            // Janela de saída de stock (S6-04)
            if (tipo == SaidaStockViewController.class) {

                return new SaidaStockViewController(
                        gestaoStockController
                );
            }

            // Janela do histórico de movimentos de um produto (S9-08)
            if (tipo == HistoricoMovimentosViewController.class) {

                return new HistoricoMovimentosViewController(
                        gestaoStockController
                );
            }

            // Janela das unidades dos produtos (S7-02)
            if (tipo == UnidadesProdutosViewController.class) {

                return new UnidadesProdutosViewController(
                        gestaoStockController
                );
            }


            // Fornecedores, XSD e aprovação das entregas
            if (tipo == ImportacaoFornecedorViewController.class) {

                return new ImportacaoFornecedorViewController(
                        importacaoFornecedorController
                );
            }

            if (tipo == AprovacaoImportacoesViewController.class) {

                return new AprovacaoImportacoesViewController(
                        aprovacaoImportacoesController
                );
            }

            if (tipo == GestaoFornecedoresViewController.class) {

                return new GestaoFornecedoresViewController(
                        gestaoFornecedoresController
                );
            }


            throw new IllegalArgumentException(
                    "View desconhecida: " + tipo.getName()
            );
        });


        // ---- Arranque ----------------------------------------

        Navegador.mudarPara(
                "LoginView.fxml",
                "Hotel4You - Login"
        );

        stage.show();

        avisarSeNaoHouverLigacao();
    }


    // Verifica a ligação à base de dados em segundo plano, para a janela de login abrir logo (S6-01).
    // A ligação aberta fica no pool, por isso o primeiro ecrã já não espera por ela (S7-05).
    // Se for a rede, o SegundoPlano já mostrou "Tentar novamente"; os outros erros (ex.: falta o
    // db.properties) aparecem aqui. A aplicação continua aberta.
    private void avisarSeNaoHouverLigacao() {

        SegundoPlano.executar(
                "Verificar ligação à base de dados",
                () -> {
                    DBConnection.verificarLigacao();
                    return null;
                },
                semErro -> { },
                erro -> {
                    if (!DBConnection.eFalhaDeLigacao(erro)) {
                        mostrarAlerta("Sem ligação à base de dados", erro.getMessage());
                    }
                }
        );
    }


    // Ao fechar a aplicação, fecha as ligações guardadas no pool (S7-05).
    @Override
    public void stop() {

        DBConnection.fecharTodas();
    }


    // Mostra numa janela um erro que nenhum ecrã tratou. Se a causa for a base de dados,
    // mostra a mensagem do DAO (ex.: "Não foi possível ligar à base de dados...").
    private static void mostrarErroNaoTratado(Throwable erro) {

        erro.printStackTrace();

        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {

            if (causa instanceof DAOException || causa instanceof AcessoDadosException) {

                mostrarAlerta("Erro no acesso à base de dados", causa.getMessage());
                return;
            }
        }

        mostrarAlerta("Ocorreu um erro inesperado", "Tente novamente. Detalhe: " + erro);
    }


    // Mostra uma janela de erro (sempre na thread do JavaFX).
    private static void mostrarAlerta(String cabecalho, String mensagem) {

        Platform.runLater(() -> {

            Alert alerta = new Alert(
                    Alert.AlertType.ERROR,
                    mensagem
            );

            alerta.setTitle("Hotel4You");

            alerta.setHeaderText(cabecalho);

            alerta.show();
        });
    }


    public static void main(String[] args) {

        launch(args);
    }
}
