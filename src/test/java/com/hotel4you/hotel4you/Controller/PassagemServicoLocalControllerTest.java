package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.Controller.PassagemController.InfoCartao;
import com.hotel4you.hotel4you.DAO.*;
import com.hotel4you.hotel4you.Model.*;
import com.hotel4you.hotel4you.Model.enums.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes do acesso por serviço, de ponta a ponta (sem base de dados): o gestor cria o local (campo de padel)
 * e o serviço ligado a ele; o cartão do cliente só abre o local se a reserva tiver o serviço; as picagens ficam
 * registadas no local e o gestor consulta-as por local.
 */
class PassagemServicoLocalControllerTest {

    private static final int CARTAO_CLIENTE = 1001;
    private static final int CARTAO_MESTRE = 2;
    private static final int CARTAO_RECECIONISTA = 202;
    private static final String NIF = "123456789";
    private static final String PADEL = "CAMPO_DE_PADEL";

    private Sessao sessao;
    private PassagemDAOMemoriaComAcessos passagens;
    private ServicoDAOMemoria servicos;
    private ReservaDAOMemoria reservas;
    private GestaoLocaisController locais;
    private GestaoServicosController gestaoServicos;
    private PassagemController controller;
    private Reserva reserva;
    private Servico aluguerPadel;

    @BeforeEach
    void preparar() {
        sessao = new Sessao();
        sessao.iniciar(Utilizador.novo("gestor", "gestor123", "Gestor", Perfil.GESTOR));
        passagens = new PassagemDAOMemoriaComAcessos();
        servicos = new ServicoDAOMemoria();
        reservas = new ReservaDAOMemoria();
        CartaoDAOMemoria cartoes = new CartaoDAOMemoria();
        QuartoDAOMemoria quartos = new QuartoDAOMemoria();
        UtilizadorDAOMemoria utilizadores = new UtilizadorDAOMemoria();

        Quarto quarto202 = quartos.inserir(new Quarto(0, 202, 2, "", TipoQuarto.DUPLO,
                new BigDecimal("80.00"), Vista.MAR, true));
        CartaoMagnetico cartaoCliente = cartoes.inserir(new CartaoMagnetico(CARTAO_CLIENTE, false));
        cartoes.inserir(new CartaoMagnetico(CARTAO_MESTRE, true));
        Utilizador rececionista = utilizadores.inserir(new Utilizador(0, "rececao", "hash", "rececao",
                Perfil.RECECIONISTA, true));
        cartoes.inserir(new CartaoMagnetico(0, CARTAO_RECECIONISTA, false, true, rececionista.getId()));

        reserva = reservas.inserir(new Reserva(0, new Cliente(1, "Maria", NIF, "910000000"), quarto202,
                LocalDate.now(), LocalDate.now().plusDays(2)));
        reserva.fazerCheckIn(cartaoCliente);
        reservas.atualizar(reserva);

        locais = new GestaoLocaisController(passagens, servicos, sessao);
        gestaoServicos = new GestaoServicosController(servicos, null, passagens, sessao);
        controller = new PassagemController(passagens, cartoes, reservas, quartos, utilizadores, sessao);

        // O que o gestor faz nas janelas: cria o local e o serviço ligado a ele.
        locais.criarLocal("Campo de padel", 1, true);
        aluguerPadel = gestaoServicos.criarServico(TipoServico.SERVICO, "Aluguer do campo (hora)", "Desporto", "",
                new BigDecimal("20.00"), TipoCobranca.POR_UNIDADE, null, 0, PADEL);
    }

    private void clienteContrataOServico(Servico servico) {
        reserva.adicionarConsumo(new ConsumoServico(servico, 1, LocalDate.now()));
        reservas.atualizar(reserva);
    }

    @Test
    void oLocalCriadoApareceNaPicagemDeTodosOsCartoes() {
        assertEquals(9, controller.listarLocais().size());
        assertTrue(controller.informacaoDoCartao(CARTAO_CLIENTE).codigosLocais().contains(PADEL));
        assertTrue(controller.informacaoDoCartao(CARTAO_MESTRE).codigosLocais().contains(PADEL));
    }

    @Test
    void servicoCriadoComLocalAutomaticoApareceNaPicagemESoAbreSeEstiverNaReserva() {
        Servico torneio = gestaoServicos.criarServico(TipoServico.SERVICO, "Torneio de ténis", "Desporto", "",
                new BigDecimal("30.00"), TipoCobranca.POR_UNIDADE, null, 0, null, 1);

        // Aparece na lista de locais da picagem, para qualquer cartão de cliente.
        assertTrue(controller.listarLocais().stream().anyMatch(l -> l.getCodigo().equals("TORNEIO_DE_TENIS")));
        assertTrue(controller.informacaoDoCartao(CARTAO_CLIENTE).codigosLocais().contains("TORNEIO_DE_TENIS"));

        // Mas só abre se o serviço estiver incluído na reserva.
        assertThrows(AcessoRecusadoException.class,
                () -> controller.picar(CARTAO_CLIENTE, NIF, "TORNEIO_DE_TENIS", null));

        clienteContrataOServico(torneio);

        assertEquals("TORNEIO_DE_TENIS", controller.picar(CARTAO_CLIENTE, NIF, "TORNEIO_DE_TENIS", null).getLocal());
    }

    @Test
    void clienteSemOServicoNaReservaNaoPicaNoLocal() {
        assertThrows(AcessoRecusadoException.class, () -> controller.picar(CARTAO_CLIENTE, NIF, PADEL, null));

        assertTrue(passagens.guardadas().isEmpty());
    }

    @Test
    void clienteComOServicoNaReservaPicaERegistaAPassagemNoLocal() {
        clienteContrataOServico(aluguerPadel);

        Passagem passagem = controller.picar(CARTAO_CLIENTE, NIF, PADEL, null);

        assertEquals(PADEL, passagem.getLocal());
        assertEquals(CARTAO_CLIENTE, passagem.getNumeroCartao());
        assertNull(passagem.getIdQuarto());
        assertEquals(1, passagens.guardadas().size());
    }

    @Test
    void asPicagensNoLocalConsultamsePorLocal() {
        clienteContrataOServico(aluguerPadel);
        controller.picar(CARTAO_CLIENTE, NIF, PADEL, null);
        controller.picar(CARTAO_CLIENTE, NIF, "QUARTO", 202);
        controller.picar(CARTAO_CLIENTE, NIF, PADEL, null);

        List<Passagem> noPadel = controller.consultarLocal(PADEL);

        assertEquals(2, noPadel.size());
        assertTrue(noPadel.stream().allMatch(p -> p.getLocal().equals(PADEL) && p.getNumeroCartao() == CARTAO_CLIENTE));
        assertEquals(3, controller.consultarCartao(CARTAO_CLIENTE).size());
    }

    @Test
    void oNifContinuaAserExigidoNoLocalNovo() {
        clienteContrataOServico(aluguerPadel);

        assertThrows(IllegalArgumentException.class, () -> controller.picar(CARTAO_CLIENTE, " ", PADEL, null));
        assertThrows(AcessoRecusadoException.class, () -> controller.picar(CARTAO_CLIENTE, "999999999", PADEL, null));
    }

    @Test
    void servicoDeOutroLocalNaoAbreOCampoDePadel() {
        locais.criarLocal("Sauna", 1, true);
        Servico sauna = gestaoServicos.criarServico(TipoServico.SERVICO, "Sauna (sessão)", "Bem-estar", "",
                new BigDecimal("15.00"), TipoCobranca.POR_UNIDADE, null, 0, "SAUNA");
        clienteContrataOServico(sauna);

        assertThrows(AcessoRecusadoException.class, () -> controller.picar(CARTAO_CLIENTE, NIF, PADEL, null));
        assertEquals("SAUNA", controller.picar(CARTAO_CLIENTE, NIF, "SAUNA", null).getLocal());
    }

    @Test
    void depoisDeOGestorTirarOLocalDoServicoOCartaoDeixaDeAbrir() {
        clienteContrataOServico(aluguerPadel);
        controller.picar(CARTAO_CLIENTE, NIF, PADEL, null);

        gestaoServicos.editarServico(aluguerPadel.getId(), TipoServico.SERVICO, "Aluguer do campo (hora)", "Desporto",
                "", new BigDecimal("20.00"), TipoCobranca.POR_UNIDADE, true, null, 0, null);

        assertThrows(AcessoRecusadoException.class, () -> controller.picar(CARTAO_CLIENTE, NIF, PADEL, null));
        // A passagem que já estava registada continua no local.
        assertEquals(1, controller.consultarLocal(PADEL).size());
    }

    @Test
    void localQueNaoExigeServicoAbreSemServicoNaReserva() {
        locais.criarLocal("Miradouro", 1, false);

        assertEquals("MIRADOURO", controller.picar(CARTAO_CLIENTE, NIF, "MIRADOURO", null).getLocal());
    }

    @Test
    void cartaoMestreAbreOLocalSemServico() {
        Passagem passagem = controller.picar(CARTAO_MESTRE, null, PADEL, null);

        assertEquals(PADEL, passagem.getLocal());
    }

    @Test
    void funcionarioSoAbreOLocalNovoSeOPerfilTiverAcesso() {
        assertThrows(AcessoRecusadoException.class, () -> controller.picar(CARTAO_RECECIONISTA, null, PADEL, null));
        InfoCartao antes = controller.informacaoDoCartao(CARTAO_RECECIONISTA);
        assertTrue(!antes.codigosLocais().contains(PADEL));

        passagens.definirAcessos(Perfil.RECECIONISTA, Set.of(LocalHotel.RECECAO, PADEL));

        assertEquals(PADEL, controller.picar(CARTAO_RECECIONISTA, null, PADEL, null).getLocal());
        assertTrue(controller.informacaoDoCartao(CARTAO_RECECIONISTA).codigosLocais().contains(PADEL));
    }
}
