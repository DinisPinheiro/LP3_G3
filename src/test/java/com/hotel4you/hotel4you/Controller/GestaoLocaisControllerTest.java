package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.DAOException;
import com.hotel4you.hotel4you.DAO.PassagemDAOMemoria;
import com.hotel4you.hotel4you.DAO.ServicoDAOMemoria;
import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Model.Passagem;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoCobranca;
import com.hotel4you.hotel4you.Model.enums.TipoServico;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes da configuração dos locais do hotel (só o gestor): criar um local novo (o campo de padel), editá-lo,
 * removê-lo e as regras que o protegem (nome repetido, locais base, serviços e passagens ligados).
 */
class GestaoLocaisControllerTest {

    private Sessao sessao;
    private PassagemDAOMemoria passagens;
    private ServicoDAOMemoria servicos;
    private GestaoLocaisController controller;

    @BeforeEach
    void preparar() {
        sessao = new Sessao();
        sessao.iniciar(Utilizador.novo("gestor", "gestor123", "Gestor", Perfil.GESTOR));
        passagens = new PassagemDAOMemoria();
        servicos = new ServicoDAOMemoria();
        controller = new GestaoLocaisController(passagens, servicos, sessao);
    }

    // ---------------------------------------------------------------- criar

    @Test
    void gestorCriaUmLocalComOCodigoGeradoDoNome() {
        LocalHotel padel = controller.criarLocal("  Campo de padel ", 1, true);

        assertTrue(padel.getId() > 0);
        assertEquals("CAMPO_DE_PADEL", padel.getCodigo());
        assertEquals("Campo de padel", padel.getNome());
        assertEquals(1, padel.getPiso());
        assertTrue(padel.isExigeServico());
        assertEquals(9, controller.consultarLocais().size());
    }

    @Test
    void oLocalNovoApareceNaPicagemEFicaGuardado() {
        controller.criarLocal("Campo de padel", 1, true);

        assertTrue(passagens.procurarLocal("CAMPO_DE_PADEL").isPresent());
        assertTrue(passagens.listarLocais().stream().anyMatch(l -> l.getCodigo().equals("CAMPO_DE_PADEL")));
    }

    @Test
    void localPodeNaoExigirServico() {
        LocalHotel miradouro = controller.criarLocal("Miradouro", 1, false);

        assertFalse(miradouro.isExigeServico());
    }

    @Test
    void nomeEPisoSaoObrigatorios() {
        assertThrows(IllegalArgumentException.class, () -> controller.criarLocal(" ", 1, true));
        assertThrows(IllegalArgumentException.class, () -> controller.criarLocal(null, 1, true));
        assertThrows(IllegalArgumentException.class, () -> controller.criarLocal("Campo de padel", null, true));
        assertThrows(IllegalArgumentException.class, () -> controller.criarLocal("Campo de padel", 7, true));
        assertThrows(IllegalArgumentException.class, () -> controller.criarLocal("Campo de padel", -2, true));
        assertEquals(8, passagens.listarLocais().size());
    }

    @Test
    void nomeSemLetrasNemNumerosEhRecusado() {
        assertThrows(IllegalArgumentException.class, () -> controller.criarLocal("---", 1, true));
    }

    @Test
    void nomeDemasiadoGrandeEhRecusado() {
        assertThrows(IllegalArgumentException.class, () -> controller.criarLocal("A".repeat(61), 1, true));
    }

    @Test
    void naoSePodeCriarDoisLocaisComOMesmoNome() {
        controller.criarLocal("Campo de padel", 1, true);

        assertThrows(IllegalArgumentException.class, () -> controller.criarLocal("campo de PADEL", 1, true));
        assertThrows(IllegalArgumentException.class, () -> controller.criarLocal("Campo-de-padel", 0, false));
        assertEquals(9, passagens.listarLocais().size());
    }

    @Test
    void naoSePodeCriarUmLocalComONomeDeUmLocalBase() {
        assertThrows(IllegalArgumentException.class, () -> controller.criarLocal("Piscina", 1, true));
        assertThrows(IllegalArgumentException.class, () -> controller.criarLocal("Receção", 0, false));
    }

    // ---------------------------------------------------------------- editar

    @Test
    void gestorEditaONomeOPisoEAExigenciaDeServicoSemMudarOCodigo() {
        controller.criarLocal("Campo de padel", 1, true);

        controller.editarLocal("CAMPO_DE_PADEL", "Campo de padel 1", 0, false);

        LocalHotel editado = passagens.procurarLocal("CAMPO_DE_PADEL").orElseThrow();
        assertEquals("Campo de padel 1", editado.getNome());
        assertEquals(0, editado.getPiso());
        assertFalse(editado.isExigeServico());
        assertEquals(9, passagens.listarLocais().size());
    }

    @Test
    void editarPodeManterOMesmoNome() {
        controller.criarLocal("Campo de padel", 1, true);

        controller.editarLocal("campo_de_padel", "Campo de padel", 2, true);

        assertEquals(2, passagens.procurarLocal("CAMPO_DE_PADEL").orElseThrow().getPiso());
    }

    @Test
    void editarNaoPodeUsarONomeDeOutroLocal() {
        controller.criarLocal("Campo de padel", 1, true);
        controller.criarLocal("Campo de ténis", 1, true);

        assertThrows(IllegalArgumentException.class,
                () -> controller.editarLocal("CAMPO_DE_TENIS", "Campo de padel", 1, true));
    }

    @Test
    void editarUmLocalQueNaoExisteEhRecusado() {
        assertThrows(IllegalArgumentException.class, () -> controller.editarLocal("NAO_EXISTE", "Nome", 1, true));
        assertThrows(IllegalArgumentException.class, () -> controller.editarLocal(null, "Nome", 1, true));
    }

    @Test
    void oQuartoSoMudaDeNomeENuncaTemPisoNemExigeServico() {
        controller.editarLocal(LocalHotel.QUARTO, "Quarto de dormir", 3, true);

        LocalHotel quarto = passagens.procurarLocal(LocalHotel.QUARTO).orElseThrow();
        assertEquals("Quarto de dormir", quarto.getNome());
        assertNull(quarto.getPiso());
        assertFalse(quarto.isExigeServico());
    }

    // ---------------------------------------------------------------- remover

    @Test
    void gestorRemoveUmLocalQueCriouEQueNuncaFoiUsado() {
        controller.criarLocal("Campo de padel", 1, true);

        controller.removerLocal("CAMPO_DE_PADEL");

        assertTrue(passagens.procurarLocal("CAMPO_DE_PADEL").isEmpty());
        assertEquals(8, passagens.listarLocais().size());
    }

    @Test
    void osLocaisBaseNaoSePodemRemover() {
        for (String codigo : List.of(LocalHotel.QUARTO, LocalHotel.RESTAURANTE, LocalHotel.PISCINA, LocalHotel.COZINHA,
                LocalHotel.RECECAO, LocalHotel.BAR, LocalHotel.CONFERENCIAS, LocalHotel.ARMAZEM)) {
            assertTrue(controller.isLocalBase(codigo), codigo);
            assertThrows(IllegalArgumentException.class, () -> controller.removerLocal(codigo), codigo);
        }
        assertEquals(8, passagens.listarLocais().size());
    }

    @Test
    void localComServicosLigadosNaoSePodeRemover() {
        LocalHotel padel = controller.criarLocal("Campo de padel", 1, true);
        Servico aluguer = new Servico(0, TipoServico.SERVICO, "Aluguer do campo", "", "", new BigDecimal("20.00"),
                TipoCobranca.POR_UNIDADE, true);
        aluguer.ligarLocal(padel);
        servicos.inserir(aluguer);

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> controller.removerLocal("CAMPO_DE_PADEL"));

        assertTrue(erro.getMessage().contains("Aluguer do campo"));
        assertTrue(passagens.procurarLocal("CAMPO_DE_PADEL").isPresent());
    }

    @Test
    void localComPassagensRegistadasNaoSePodeRemover() {
        controller.criarLocal("Campo de padel", 1, true);
        passagens.inserir(new Passagem(0, 1, 1001, null, null, "CAMPO_DE_PADEL", LocalDateTime.now()));

        assertThrows(DAOException.class, () -> controller.removerLocal("CAMPO_DE_PADEL"));
        assertTrue(passagens.procurarLocal("CAMPO_DE_PADEL").isPresent());
    }

    @Test
    void removerUmLocalQueNaoExisteEhRecusado() {
        assertThrows(IllegalArgumentException.class, () -> controller.removerLocal("NAO_EXISTE"));
    }

    // ---------------------------------------------------------------- serviços do local

    @Test
    void listaOsServicosLigadosAUmLocal() {
        LocalHotel padel = controller.criarLocal("Campo de padel", 1, true);
        Servico aluguer = new Servico(0, TipoServico.SERVICO, "Aluguer do campo", "", "", new BigDecimal("20.00"),
                TipoCobranca.POR_UNIDADE, true);
        aluguer.ligarLocal(padel);
        servicos.inserir(aluguer);
        servicos.inserir(new Servico(0, TipoServico.SERVICO, "Spa", "", "", new BigDecimal("30.00"),
                TipoCobranca.POR_UNIDADE, true));

        List<Servico> ligados = controller.consultarServicosDoLocal("campo_de_padel");

        assertEquals(1, ligados.size());
        assertEquals("Aluguer do campo", ligados.get(0).getNome());
        assertTrue(controller.consultarServicosDoLocal(LocalHotel.PISCINA).isEmpty());
    }

    // ---------------------------------------------------------------- permissões

    @Test
    void soOGestorConfiguraOsLocais() {
        sessao.terminar();
        sessao.iniciar(Utilizador.novo("rececao", "rececao123", "Rececionista", Perfil.RECECIONISTA));

        assertThrows(SecurityException.class, controller::consultarLocais);
        assertThrows(SecurityException.class, () -> controller.criarLocal("Campo de padel", 1, true));
        assertThrows(SecurityException.class, () -> controller.editarLocal(LocalHotel.BAR, "Bar", 0, false));
        assertThrows(SecurityException.class, () -> controller.removerLocal(LocalHotel.BAR));
        assertThrows(SecurityException.class, () -> controller.consultarServicosDoLocal(LocalHotel.BAR));
    }

    @Test
    void semSessaoNaoSeConfiguramLocais() {
        sessao.terminar();

        assertThrows(SecurityException.class, () -> controller.criarLocal("Campo de padel", 1, true));
        assertNotNull(passagens);
    }
}
