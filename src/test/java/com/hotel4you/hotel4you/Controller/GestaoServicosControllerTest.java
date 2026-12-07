package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.ServicoDAOMemoria;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoCobranca;
import com.hotel4you.hotel4you.Model.enums.TipoServico;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S8-05: gravar um serviço fica guardado à primeira e aparece na lista; as listas vêm ordenadas e o gestor
 * recebe mensagens claras quando o serviço não pode ser gravado.
 */
class GestaoServicosControllerTest {

    private static final BigDecimal PRECO = new BigDecimal("8.50");

    private ServicoDAOMemoria servicos;
    private Sessao sessao;
    private GestaoServicosController controller;

    @BeforeEach
    void preparar() {
        servicos = new ServicoDAOMemoria();
        sessao = new Sessao();
        sessao.iniciar(Utilizador.novo("gestor", "gestor123", "Gestor", Perfil.GESTOR));
        controller = new GestaoServicosController(servicos, sessao);
    }

    private Servico criar(TipoServico tipo, String nome, String categoria) {
        return controller.criarServico(tipo, nome, categoria, "", PRECO, TipoCobranca.POR_UNIDADE);
    }

    @Test
    void servicoGravadoUmaSoVezFicaGuardadoEApareceNaLista() {
        Servico criado = controller.criarServico(TipoServico.SERVICO, "Spa", "Bem-estar", "Massagem de 30 minutos",
                PRECO, TipoCobranca.POR_UNIDADE);

        assertTrue(criado.getId() > 0, "tem identificador logo à primeira");
        List<Servico> lista = controller.consultarServicos();
        assertEquals(1, lista.size());
        assertEquals("Spa", lista.get(0).getNome());
        assertEquals("Bem-estar", lista.get(0).getCategoria());
        assertEquals("Massagem de 30 minutos", lista.get(0).getDescricao());
        assertEquals(0, PRECO.compareTo(lista.get(0).getValor()));
        assertTrue(lista.get(0).isAtivo(), "o serviço novo fica ativo");
    }

    @Test
    void precoGravadoComDuasCasasDecimais() {
        Servico criado = controller.criarServico(TipoServico.EXTRA, "Agua", "Minibar", "", new BigDecimal("2.5"),
                TipoCobranca.POR_UNIDADE);

        assertEquals("2.50", criado.getValor().toPlainString());
    }

    @Test
    void aListaVemOrdenadaPorTipoCategoriaENome() {
        criar(TipoServico.SERVICO, "Spa", "Bem-estar");
        criar(TipoServico.EXTRA, "cerveja", "Minibar");
        criar(TipoServico.EXTRA, "Batatas", "Snacks");
        criar(TipoServico.SERVICO, "Aula de yoga", "Bem-estar");
        criar(TipoServico.EXTRA, "Agua", "Minibar");

        List<String> nomes = controller.consultarServicos().stream().map(Servico::getNome).toList();

        assertEquals(List.of("Agua", "cerveja", "Batatas", "Aula de yoga", "Spa"), nomes);
    }

    @Test
    void servicoNovoApareceNoSitioCertoDaListaOrdenada() {
        criar(TipoServico.SERVICO, "Spa", "Bem-estar");
        criar(TipoServico.SERVICO, "Sauna", "Bem-estar");

        criar(TipoServico.SERVICO, "Massagem", "Bem-estar");

        List<String> nomes = controller.consultarServicos().stream().map(Servico::getNome).toList();
        assertEquals(List.of("Massagem", "Sauna", "Spa"), nomes);
    }

    @Test
    void nomeRepetidoNaoEGravadoEDaMensagemClara() {
        criar(TipoServico.SERVICO, "Spa", "Bem-estar");

        IllegalArgumentException erro = assertThrows(IllegalArgumentException.class,
                () -> criar(TipoServico.SERVICO, "SPA", "Outra"));

        assertEquals("Já existe um serviço ou extra com o nome 'SPA'.", erro.getMessage());
        assertEquals(1, controller.consultarServicos().size());
    }

    @Test
    void dadosInvalidosNaoSaoGravados() {
        assertThrows(IllegalArgumentException.class, () -> criar(TipoServico.SERVICO, " ", "Bem-estar"));
        assertThrows(IllegalArgumentException.class, () -> controller.criarServico(TipoServico.SERVICO, "Spa", "",
                "", new BigDecimal("-1"), TipoCobranca.POR_UNIDADE));
        assertThrows(IllegalArgumentException.class, () -> controller.criarServico(TipoServico.SERVICO, "Spa", "",
                "", null, TipoCobranca.POR_UNIDADE));
        assertThrows(IllegalArgumentException.class, () -> controller.criarServico(null, "Spa", "", "", PRECO,
                TipoCobranca.POR_UNIDADE));

        assertTrue(controller.consultarServicos().isEmpty());
    }

    @Test
    void soOGestorGravaServicos() {
        sessao.iniciar(Utilizador.novo("rececao", "rececao123", "Rececionista", Perfil.RECECIONISTA));

        assertThrows(SecurityException.class, () -> criar(TipoServico.SERVICO, "Spa", "Bem-estar"));
    }

    @Test
    void rececionistaSoVeOsServicosAtivosEPelaMesmaOrdem() {
        criar(TipoServico.SERVICO, "Spa", "Bem-estar");
        Servico sauna = criar(TipoServico.SERVICO, "Sauna", "Bem-estar");
        controller.editarServico(sauna.getId(), TipoServico.SERVICO, "Sauna", "Bem-estar", "", PRECO,
                TipoCobranca.POR_UNIDADE, false);
        criar(TipoServico.EXTRA, "Agua", "Minibar");
        sessao.iniciar(Utilizador.novo("rececao", "rececao123", "Rececionista", Perfil.RECECIONISTA));

        List<String> nomes = controller.consultarServicos().stream().map(Servico::getNome).toList();

        assertEquals(List.of("Agua", "Spa"), nomes);
    }
}
