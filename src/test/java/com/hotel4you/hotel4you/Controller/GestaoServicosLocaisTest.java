package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.PassagemDAOMemoria;
import com.hotel4you.hotel4you.DAO.ServicoDAOMemoria;
import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoCobranca;
import com.hotel4you.hotel4you.Model.enums.TipoServico;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes da ligação entre serviços e locais do hotel: o gestor escolhe, ao criar ou editar um serviço, o local
 * onde o cartão pode ser picado por quem tem o serviço na reserva.
 */
class GestaoServicosLocaisTest {

    private static final BigDecimal PRECO = new BigDecimal("20.00");

    private Sessao sessao;
    private PassagemDAOMemoria passagens;
    private ServicoDAOMemoria servicos;
    private GestaoServicosController controller;

    @BeforeEach
    void preparar() {
        sessao = new Sessao();
        sessao.iniciar(Utilizador.novo("gestor", "gestor123", "Gestor", Perfil.GESTOR));
        passagens = new PassagemDAOMemoria();
        servicos = new ServicoDAOMemoria();
        controller = new GestaoServicosController(servicos, null, passagens, sessao);
        new GestaoLocaisController(passagens, servicos, sessao).criarLocal("Campo de padel", 1, true);
    }

    private Servico criarComLocal(String nome, String codigoLocal) {
        return controller.criarServico(TipoServico.SERVICO, nome, "Desporto", "", PRECO, TipoCobranca.POR_UNIDADE,
                null, 0, codigoLocal);
    }

    @Test
    void servicoCriadoComLocalFicaLigadoAoLocal() {
        Servico aluguer = criarComLocal("Aluguer do campo (hora)", "CAMPO_DE_PADEL");

        assertTrue(aluguer.temLocal());
        assertEquals("CAMPO_DE_PADEL", aluguer.getLocal().getCodigo());
        Servico guardado = servicos.procurarPorId(aluguer.getId()).orElseThrow();
        assertEquals("CAMPO_DE_PADEL", guardado.getLocal().getCodigo());
        assertEquals("Campo de padel", guardado.getLocal().getNome());
    }

    @Test
    void servicoCriadoSemLocalNaoTemLocal() {
        Servico spa = criarComLocal("Spa", null);
        Servico sauna = criarComLocal("Sauna", "  ");

        assertFalse(spa.temLocal());
        assertFalse(sauna.temLocal());
    }

    @Test
    void oCodigoDoLocalNaoDependeDeMaiusculas() {
        Servico aluguer = criarComLocal("Aluguer do campo (hora)", "campo_de_padel");

        assertEquals("CAMPO_DE_PADEL", aluguer.getLocal().getCodigo());
    }

    @Test
    void localQueNaoExisteEhRecusadoESemGuardarOServico() {
        assertThrows(IllegalArgumentException.class, () -> criarComLocal("Aluguer do campo (hora)", "NAO_EXISTE"));

        assertTrue(servicos.listarTodos().isEmpty());
    }

    @Test
    void oQuartoNaoPodeSerOLocalDeUmServico() {
        assertThrows(IllegalArgumentException.class, () -> criarComLocal("Limpeza", LocalHotel.QUARTO));

        assertTrue(servicos.listarTodos().isEmpty());
    }

    @Test
    void editarPodeLigarMudarETirarOLocal() {
        Servico aluguer = criarComLocal("Aluguer do campo (hora)", null);

        controller.editarServico(aluguer.getId(), TipoServico.SERVICO, "Aluguer do campo (hora)", "Desporto", "",
                PRECO, TipoCobranca.POR_UNIDADE, true, null, 0, "CAMPO_DE_PADEL");
        assertEquals("CAMPO_DE_PADEL", servicos.procurarPorId(aluguer.getId()).orElseThrow().getLocal().getCodigo());

        controller.editarServico(aluguer.getId(), TipoServico.SERVICO, "Aluguer do campo (hora)", "Desporto", "",
                PRECO, TipoCobranca.POR_UNIDADE, true, null, 0, LocalHotel.PISCINA);
        assertEquals(LocalHotel.PISCINA, servicos.procurarPorId(aluguer.getId()).orElseThrow().getLocal().getCodigo());

        controller.editarServico(aluguer.getId(), TipoServico.SERVICO, "Aluguer do campo (hora)", "Desporto", "",
                PRECO, TipoCobranca.POR_UNIDADE, true, null, 0, null);
        assertNull(servicos.procurarPorId(aluguer.getId()).orElseThrow().getLocal());
    }

    @Test
    void editarSemEscolherOLocalMantemOLocalLigado() {
        Servico aluguer = criarComLocal("Aluguer do campo (hora)", "CAMPO_DE_PADEL");

        controller.editarServico(aluguer.getId(), TipoServico.SERVICO, "Aluguer do campo (hora)", "Desporto", "",
                new BigDecimal("25.00"), TipoCobranca.POR_UNIDADE, true);

        Servico lido = servicos.procurarPorId(aluguer.getId()).orElseThrow();
        assertEquals("CAMPO_DE_PADEL", lido.getLocal().getCodigo());
        assertEquals(new BigDecimal("25.00"), lido.getValor());
    }

    @Test
    void editarComLocalInvalidoNaoAlteraOServico() {
        Servico aluguer = criarComLocal("Aluguer do campo (hora)", "CAMPO_DE_PADEL");

        assertThrows(IllegalArgumentException.class, () -> controller.editarServico(aluguer.getId(),
                TipoServico.SERVICO, "Aluguer do campo (hora)", "Desporto", "", PRECO, TipoCobranca.POR_UNIDADE,
                true, null, 0, LocalHotel.QUARTO));
    }

    @Test
    void consultarLocaisDaOsLocaisDoHotelSemOQuarto() {
        List<LocalHotel> locais = controller.consultarLocais();

        assertEquals(8, locais.size());
        assertTrue(locais.stream().noneMatch(LocalHotel::isQuarto));
        assertTrue(locais.stream().anyMatch(l -> l.getCodigo().equals("CAMPO_DE_PADEL")));
    }

    @Test
    void semAcessoAosLocaisNaoHaLocaisParaLigar() {
        GestaoServicosController semLocais = new GestaoServicosController(servicos, null, sessao);

        assertTrue(semLocais.consultarLocais().isEmpty());
        assertThrows(IllegalStateException.class, () -> semLocais.criarServico(TipoServico.SERVICO, "Aluguer",
                "", "", PRECO, TipoCobranca.POR_UNIDADE, null, 0, "CAMPO_DE_PADEL"));
    }


    // ---------------------------------------------------------------- serviço que cria o seu local

    @Test
    void servicoPodeCriarOSeuLocalComONomeDoServico() {
        Servico torneio = controller.criarServico(TipoServico.SERVICO, "Torneio de ténis", "Desporto", "", PRECO,
                TipoCobranca.POR_UNIDADE, null, 0, null, 0);

        assertEquals("TORNEIO_DE_TENIS", torneio.getLocal().getCodigo());
        assertEquals("Torneio de ténis", torneio.getLocal().getNome());
        assertEquals(0, torneio.getLocal().getPiso());
        assertTrue(torneio.getLocal().isExigeServico());
        assertTrue(passagens.procurarLocal("TORNEIO_DE_TENIS").isPresent());
        assertEquals(10, passagens.listarLocais().size());
    }

    @Test
    void localEscolhidoTemPrioridadeSobreCriarUmNovo() {
        Servico aluguer = controller.criarServico(TipoServico.SERVICO, "Aluguer 2", "", "", PRECO,
                TipoCobranca.POR_UNIDADE, null, 0, "CAMPO_DE_PADEL", 1);

        assertEquals("CAMPO_DE_PADEL", aluguer.getLocal().getCodigo());
        assertTrue(passagens.procurarLocal("ALUGUER_2").isEmpty());
    }

    @Test
    void doisServicosComOMesmoNomeDeLocalReaproveitamOLocal() {
        // O serviço "Sauna" cria o local SAUNA; um serviço desativado e recriado com o mesmo código reaproveita-o.
        Servico sauna = controller.criarServico(TipoServico.SERVICO, "Sauna", "", "", PRECO,
                TipoCobranca.POR_UNIDADE, null, 0, null, 1);
        controller.editarServico(sauna.getId(), TipoServico.SERVICO, "Sauna", "", "", PRECO,
                TipoCobranca.POR_UNIDADE, true, null, 0, null, 2);

        assertEquals("SAUNA", servicos.procurarPorId(sauna.getId()).orElseThrow().getLocal().getCodigo());
        assertEquals(1, passagens.listarLocais().stream().filter(l -> l.getCodigo().equals("SAUNA")).count());
    }

    @Test
    void pisoDoLocalNovoTemDeSerValido() {
        assertThrows(IllegalArgumentException.class, () -> controller.criarServico(TipoServico.SERVICO, "Sauna",
                "", "", PRECO, TipoCobranca.POR_UNIDADE, null, 0, null, 9));
        assertTrue(servicos.listarTodos().isEmpty());
        assertTrue(passagens.procurarLocal("SAUNA").isEmpty());
    }

    @Test
    void nomeDeServicoDemasiadoGrandeNaoServeParaLocalNovo() {
        assertThrows(IllegalArgumentException.class, () -> controller.criarServico(TipoServico.SERVICO,
                "A".repeat(70), "", "", PRECO, TipoCobranca.POR_UNIDADE, null, 0, null, 1));
    }

    @Test
    void soOGestorLigaServicosAOsLocais() {
        sessao.terminar();
        sessao.iniciar(Utilizador.novo("rececao", "rececao123", "Rececionista", Perfil.RECECIONISTA));

        assertThrows(SecurityException.class, controller::consultarLocais);
        assertThrows(SecurityException.class, () -> criarComLocal("Aluguer do campo (hora)", "CAMPO_DE_PADEL"));
    }
}
