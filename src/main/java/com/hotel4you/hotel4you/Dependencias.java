package com.hotel4you.hotel4you;

import com.hotel4you.hotel4you.API.ConfiguracaoParking;
import com.hotel4you.hotel4you.API.ParkingApi;
import com.hotel4you.hotel4you.API.ParkingApiHttp;
import com.hotel4you.hotel4you.Controller.*;
import com.hotel4you.hotel4you.DAO.*;
import com.hotel4you.hotel4you.Utils.PastaImportacoes;
import com.hotel4you.hotel4you.View.*;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Liga os DAO, os Controllers e os ecrãs (ViewControllers) da aplicação.
 * <p>
 * Cada DAO e cada Controller só é criado quando um ecrã o pede pela primeira vez, e depois é
 * partilhado por todos os ecrãs. Assim, o arranque só cria o que o ecrã de login precisa (o
 * XSD e a importação de fornecedores, por exemplo, só são criados quando se abre esse ecrã).
 * A {@link Sessao} é única e partilhada por todos os controllers.
 */
final class Dependencias {

    private final Map<Class<?>, Object> criados = new HashMap<>();

    private final Sessao sessao = new Sessao();


    /**
     * Cria o ecrã (ViewController) pedido, injetando-lhe os controllers de que precisa.
     * É a fábrica que o {@code Navegador} usa para carregar os ficheiros FXML.
     *
     * @param tipo classe do ViewController
     * @return nova instância do ViewController
     * @throws IllegalArgumentException se o ecrã não for conhecido
     */
    Object criarEcra(Class<?> tipo) {

        // Utilizadores e menu
        if (tipo == LoginViewController.class) {
            return new LoginViewController(loginController());
        }
        if (tipo == MenuPrincipalViewController.class) {
            return new MenuPrincipalViewController(sessao, menuController());
        }
        if (tipo == GestaoFuncionariosViewController.class) {
            return new GestaoFuncionariosViewController(gestaoFuncionariosController());
        }

        // Clientes
        if (tipo == GestaoClientesViewController.class) {
            return new GestaoClientesViewController(gestaoClientesController());
        }

        // Quartos, vistas e serviços
        if (tipo == GestaoQuartosViewController.class) {
            return new GestaoQuartosViewController(gestaoQuartosController());
        }
        if (tipo == ConfiguracaoTipoQuartoViewController.class) {
            return new ConfiguracaoTipoQuartoViewController(gestaoQuartosController());
        }
        if (tipo == RegistoSugestaoViewController.class) {
            return new RegistoSugestaoViewController(sugestoesQueixasController());
        }
        if (tipo == ConsultaSugestoesViewController.class) {
            return new ConsultaSugestoesViewController(sugestoesQueixasController());
        }
        if (tipo == GestaoVistasViewController.class) {
            return new GestaoVistasViewController(gestaoVistasController());
        }
        if (tipo == GestaoServicosViewController.class) {
            return new GestaoServicosViewController(gestaoServicosController());
        }
        if (tipo == GestaoLocaisViewController.class) {
            return new GestaoLocaisViewController(gestaoLocaisController());
        }

        // Reservas
        if (tipo == GestaoReservasViewController.class) {
            return new GestaoReservasViewController(gestaoReservasController(), gestaoClientesController());
        }
        if (tipo == EdicaoReservaViewController.class) {
            return new EdicaoReservaViewController(edicaoReservaController());
        }
        if (tipo == ReservasAtivasViewController.class) {
            return new ReservasAtivasViewController(gestaoReservasController());
        }
        if (tipo == HistoricoReservasViewController.class) {
            return new HistoricoReservasViewController(gestaoReservasController());
        }
        if (tipo == ConsultaDisponibilidadeViewController.class) {
            return new ConsultaDisponibilidadeViewController(gestaoReservasController());
        }
        if (tipo == GestaoCancelamentoReservasViewController.class) {
            return new GestaoCancelamentoReservasViewController(gestaoReservasController());
        }

        // Estacionamento (S10-12)
        if (tipo == ConsultaEstacionamentoViewController.class) {
            return new ConsultaEstacionamentoViewController(estacionamentoController());
        }

        // Check-in e check-out
        if (tipo == CheckInCheckOutViewController.class) {
            return new CheckInCheckOutViewController(checkInCheckOutController(), gestaoReservasController());
        }

        // Picagem de cartão e consulta de passagens
        if (tipo == PicagemCartaoViewController.class) {
            return new PicagemCartaoViewController(passagemController());
        }
        if (tipo == ConsultaPassagensViewController.class) {
            return new ConsultaPassagensViewController(passagemController());
        }

        // Stock
        if (tipo == ConsultaStockViewController.class) {
            return new ConsultaStockViewController(gestaoStockController());
        }
        if (tipo == SaidaStockViewController.class) {
            return new SaidaStockViewController(gestaoStockController());
        }
        if (tipo == HistoricoMovimentosViewController.class) {
            return new HistoricoMovimentosViewController(gestaoStockController());
        }
        if (tipo == UnidadesProdutosViewController.class) {
            return new UnidadesProdutosViewController(gestaoStockController());
        }

        // Fornecedores, XSD e aprovação das entregas
        if (tipo == ImportacaoFornecedorViewController.class) {
            return new ImportacaoFornecedorViewController(importacaoFornecedorController(), loginController());
        }
        if (tipo == AprovacaoImportacoesViewController.class) {
            return new AprovacaoImportacoesViewController(aprovacaoImportacoesController());
        }
        if (tipo == GestaoFornecedoresViewController.class) {
            return new GestaoFornecedoresViewController(gestaoFornecedoresController());
        }

        throw new IllegalArgumentException("View desconhecida: " + tipo.getName());
    }


    // ---- Controllers (regras de negócio) -------------------------------------------------

    private LoginController loginController() {
        return unico(LoginController.class, () -> new LoginController(utilizadorDAO(), sessao));
    }

    private MenuController menuController() {
        return unico(MenuController.class, MenuController::new);
    }

    private GestaoFuncionariosController gestaoFuncionariosController() {
        return unico(GestaoFuncionariosController.class,
                () -> new GestaoFuncionariosController(utilizadorDAO(), cartaoDAO(), sessao));
    }

    private GestaoClientesController gestaoClientesController() {
        return unico(GestaoClientesController.class, () -> new GestaoClientesController(clienteDAO(), sessao));
    }

    private GestaoQuartosController gestaoQuartosController() {
        return unico(GestaoQuartosController.class,
                () -> new GestaoQuartosController(quartoDAO(), equipamentoDAO(), suplementoVistaDAO(),
                        stockDAO(), configuracaoTipoQuartoDAO(), sessao));
    }

    private GestaoVistasController gestaoVistasController() {
        return unico(GestaoVistasController.class,
                () -> new GestaoVistasController(suplementoVistaDAO(), sessao));
    }

    private GestaoServicosController gestaoServicosController() {
        return unico(GestaoServicosController.class,
                () -> new GestaoServicosController(servicoDAO(), stockDAO(), passagemDAO(), sessao));
    }

    private GestaoLocaisController gestaoLocaisController() {
        return unico(GestaoLocaisController.class,
                () -> new GestaoLocaisController(passagemDAO(), servicoDAO(), sessao));
    }

    private GestaoReservasController gestaoReservasController() {
        return unico(GestaoReservasController.class,
                () -> new GestaoReservasController(reservaDAO(), clienteDAO(), quartoDAO(), servicoDAO(),
                        stockDAO(), sessao, parkingApi()));
    }

    private EstacionamentoController estacionamentoController() {
        return unico(EstacionamentoController.class,
                () -> new EstacionamentoController(parkingApi(), clienteDAO(), sessao));
    }

    private EdicaoReservaController edicaoReservaController() {
        return unico(EdicaoReservaController.class,
                () -> new EdicaoReservaController(reservaDAO(), servicoDAO(), stockDAO(), sessao, parkingApi()));
    }

    private CheckInCheckOutController checkInCheckOutController() {
        return unico(CheckInCheckOutController.class,
                () -> new CheckInCheckOutController(reservaDAO(), cartaoDAO(), stockDAO(), sessao,
                        parkingApi()));
    }

    private PassagemController passagemController() {
        return unico(PassagemController.class,
                () -> new PassagemController(passagemDAO(), cartaoDAO(), reservaDAO(), quartoDAO(),
                        utilizadorDAO(), sessao));
    }

    private SugestoesQueixasController sugestoesQueixasController() {
        return unico(SugestoesQueixasController.class,
                () -> new SugestoesQueixasController(sugestaoQueixaDAO(), clienteDAO(), reservaDAO(), sessao));
    }

    private GestaoStockController gestaoStockController() {
        return unico(GestaoStockController.class, () -> new GestaoStockController(stockDAO(), sessao));
    }

    private GestaoFornecedoresController gestaoFornecedoresController() {
        return unico(GestaoFornecedoresController.class,
                () -> new GestaoFornecedoresController(fornecedorDAO(), utilizadorDAO(), sessao));
    }

    private GestaoXsdController gestaoXsdController() {
        return unico(GestaoXsdController.class, () -> new GestaoXsdController(xsdDAO(), sessao));
    }

    private ImportacaoFornecedorController importacaoFornecedorController() {
        return unico(ImportacaoFornecedorController.class,
                () -> new ImportacaoFornecedorController(importacaoDAO(), fornecedorDAO(),
                        gestaoXsdController(), sessao, pastaImportacoes()));
    }

    private AprovacaoImportacoesController aprovacaoImportacoesController() {
        return unico(AprovacaoImportacoesController.class,
                () -> new AprovacaoImportacoesController(importacaoDAO(), gestaoStockController(),
                        gestaoXsdController(), sessao, pastaImportacoes()));
    }


    /** API de estacionamento, a mesma para todos os controllers. */
    private ParkingApi parkingApi() {
        return unico(ParkingApi.class, () -> new ParkingApiHttp(ConfiguracaoParking::carregar));
    }

    /** Pasta das importações, partilhada pela importação e pela aprovação das entregas. */
    private PastaImportacoes pastaImportacoes() {
        return unico(PastaImportacoes.class, PastaImportacoes::predefinida);
    }


    // ---- DAO (acesso à base de dados) ----------------------------------------------------

    private UtilizadorDAO utilizadorDAO() {
        return unico(UtilizadorDAO.class, UtilizadorDAOSQL::new);
    }

    private ClienteDAO clienteDAO() {
        return unico(ClienteDAO.class, ClienteDAOSQL::new);
    }

    private QuartoDAO quartoDAO() {
        return unico(QuartoDAO.class, QuartoDAOSQL::new);
    }

    private EquipamentoDAO equipamentoDAO() {
        return unico(EquipamentoDAO.class, EquipamentoDAOSQL::new);
    }

    /** Preço base e equipamentos por tipo de quarto, herdados pelos quartos (S6-09). */
    private ConfiguracaoTipoQuartoDAO configuracaoTipoQuartoDAO() {
        return unico(ConfiguracaoTipoQuartoDAO.class, ConfiguracaoTipoQuartoDAOSQL::new);
    }

    private SuplementoVistaDAO suplementoVistaDAO() {
        return unico(SuplementoVistaDAO.class, SuplementoVistaDAOSQL::new);
    }

    private ServicoDAO servicoDAO() {
        return unico(ServicoDAO.class, ServicoDAOSQL::new);
    }

    private CartaoDAO cartaoDAO() {
        return unico(CartaoDAO.class, CartaoDAOSQL::new);
    }

    /** Lê o cliente, o quarto e o cartão de cada reserva na mesma ligação (S6-01). */
    private ReservaDAO reservaDAO() {
        return unico(ReservaDAO.class, ReservaDAOSQL::new);
    }

    private PassagemDAO passagemDAO() {
        return unico(PassagemDAO.class, PassagemDAOSQL::new);
    }

    private StockDAO stockDAO() {
        return unico(StockDAO.class, StockDAOSQL::new);
    }

    /** Sugestões e queixas dos clientes (S8-02). */
    private SugestaoQueixaDAO sugestaoQueixaDAO() {
        return unico(SugestaoQueixaDAO.class, SugestaoQueixaDAOSQL::new);
    }

    private FornecedorDAO fornecedorDAO() {
        return unico(FornecedorDAO.class, FornecedorDAOSQL::new);
    }

    private ImportacaoDAO importacaoDAO() {
        return unico(ImportacaoDAO.class, ImportacaoDAOSQL::new);
    }

    private XsdDAO xsdDAO() {
        return unico(XsdDAO.class, XsdDAOSQL::new);
    }


    /** Devolve a instância já criada deste tipo ou, na primeira vez, cria-a e guarda-a. */
    private <T> T unico(Class<T> tipo, Supplier<T> criar) {

        Object existente = criados.get(tipo);

        if (existente == null) {
            existente = criar.get();
            criados.put(tipo, existente);
        }

        return tipo.cast(existente);
    }
}
