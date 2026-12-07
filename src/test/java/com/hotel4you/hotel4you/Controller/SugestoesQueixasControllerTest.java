package com.hotel4you.hotel4you.Controller;

import com.hotel4you.hotel4you.DAO.ClienteDAOMemoria;
import com.hotel4you.hotel4you.DAO.ReservaDAOMemoria;
import com.hotel4you.hotel4you.DAO.SugestaoQueixaDAOMemoria;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.SugestaoQueixa;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.EstadoSugestao;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.TipoSugestao;
import com.hotel4you.hotel4you.Model.enums.Vista;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** S8-02: registo pelo rececionista, consulta e tratamento pelo gestor, e as permissões. */
class SugestoesQueixasControllerTest {

    private final Sessao sessao = new Sessao();
    private final SugestaoQueixaDAOMemoria sugestoes = new SugestaoQueixaDAOMemoria();
    private final ClienteDAOMemoria clientes = new ClienteDAOMemoria();
    private final ReservaDAOMemoria reservas = new ReservaDAOMemoria();
    private final SugestoesQueixasController controller =
            new SugestoesQueixasController(sugestoes, clientes, reservas, sessao);

    private Cliente maria;
    private Cliente rui;
    private Reserva reservaDaMaria;

    @BeforeEach
    void preparar() {
        maria = clientes.inserir(new Cliente(0, "Maria Silva", "123456789", ""));
        rui = clientes.inserir(new Cliente(0, "Rui Costa", "234567890", ""));
        Quarto quarto = new Quarto(1, 201, 2, "", TipoQuarto.DUPLO, new BigDecimal("80.00"), Vista.NENHUMA, true);
        LocalDate entrada = LocalDate.of(2026, 12, 10);
        reservaDaMaria = reservas.inserir(new Reserva(0, maria, quarto, entrada, entrada.plusDays(2)));
    }

    private void entrarComo(Perfil perfil) {
        sessao.iniciar(new Utilizador(perfil.ordinal() + 10, perfil.name().toLowerCase(), "x",
                "Utilizador " + perfil.name(), perfil, true));
    }

    @Test
    void rececionistaRegistaUmaQueixaComReserva() {
        entrarComo(Perfil.RECECIONISTA);

        SugestaoQueixa queixa = controller.registar(TipoSugestao.RECLAMACAO, maria.getId(), reservaDaMaria.getId(),
                "Barulho no corredor");

        assertTrue(queixa.getId() > 0);
        assertEquals(EstadoSugestao.ABERTA, queixa.getEstado());
        assertEquals(reservaDaMaria.getId(), queixa.getIdReserva());
        assertEquals("Utilizador RECECIONISTA", queixa.getRegistadaPor());
    }

    @Test
    void gestorTambemRegista() {
        entrarComo(Perfil.GESTOR);

        SugestaoQueixa sugestao = controller.registar(TipoSugestao.SUGESTAO, rui.getId(), null, "Mais toalhas");

        assertEquals(TipoSugestao.SUGESTAO, sugestao.getTipo());
    }

    @Test
    void outrosPerfisNaoAcedem() {
        entrarComo(Perfil.EMPRESA_RESTAURACAO);

        assertThrows(SecurityException.class,
                () -> controller.registar(TipoSugestao.SUGESTAO, maria.getId(), null, "Mais toalhas"));
        assertThrows(SecurityException.class, () -> controller.pesquisarClientes(""));
        assertThrows(SecurityException.class, () -> controller.consultar(null, null));
    }

    @Test
    void rececionistaNaoConsultaNemTrata() {
        entrarComo(Perfil.RECECIONISTA);
        SugestaoQueixa queixa = controller.registar(TipoSugestao.RECLAMACAO, maria.getId(), null, "Água fria");

        assertThrows(SecurityException.class, () -> controller.consultar(null, null));
        assertThrows(SecurityException.class, () -> controller.marcarComoTratada(queixa.getId()));
        assertFalse(controller.podeConsultar());
    }

    @Test
    void clienteEReservaTemDeExistirEAReservaSerDoCliente() {
        entrarComo(Perfil.RECECIONISTA);

        assertThrows(IllegalArgumentException.class,
                () -> controller.registar(TipoSugestao.SUGESTAO, null, null, "Mais toalhas"));
        assertThrows(IllegalArgumentException.class,
                () -> controller.registar(TipoSugestao.SUGESTAO, 999, null, "Mais toalhas"));
        assertThrows(IllegalArgumentException.class,
                () -> controller.registar(TipoSugestao.SUGESTAO, maria.getId(), 999, "Mais toalhas"));
        assertThrows(IllegalArgumentException.class,
                () -> controller.registar(TipoSugestao.RECLAMACAO, rui.getId(), reservaDaMaria.getId(), "Quarto sujo"));
        assertTrue(sugestoes.listar(null, null).isEmpty(), "nada foi guardado");
    }

    @Test
    void gestorFiltraPorTipoEEstado() {
        entrarComo(Perfil.GESTOR);
        SugestaoQueixa queixa = controller.registar(TipoSugestao.RECLAMACAO, maria.getId(), null, "Água fria");
        controller.registar(TipoSugestao.SUGESTAO, rui.getId(), null, "Mais toalhas");
        controller.marcarComoTratada(queixa.getId());

        assertEquals(2, controller.consultar(null, null).size());
        assertEquals(List.of(queixa), controller.consultar(TipoSugestao.RECLAMACAO, null));
        assertEquals(1, controller.consultar(null, EstadoSugestao.ABERTA).size());
        assertEquals(List.of(queixa), controller.consultar(TipoSugestao.RECLAMACAO, EstadoSugestao.RESOLVIDA));
        assertTrue(controller.consultar(TipoSugestao.SUGESTAO, EstadoSugestao.RESOLVIDA).isEmpty());
    }

    @Test
    void gestorColocaEmAnaliseEMarcaComoTratada() {
        entrarComo(Perfil.GESTOR);
        SugestaoQueixa queixa = controller.registar(TipoSugestao.RECLAMACAO, maria.getId(), null, "Água fria");

        assertEquals(EstadoSugestao.EM_ANALISE, controller.colocarEmAnalise(queixa.getId()).getEstado());
        SugestaoQueixa tratada = controller.marcarComoTratada(queixa.getId());

        assertTrue(tratada.estaTratada());
        assertEquals("Utilizador GESTOR", tratada.getTratadaPor());
        IllegalArgumentException outraVez = assertThrows(IllegalArgumentException.class,
                () -> controller.marcarComoTratada(queixa.getId()));
        assertTrue(outraVez.getMessage().contains("já está tratada"));
        assertThrows(IllegalArgumentException.class, () -> controller.colocarEmAnalise(queixa.getId()));
        assertThrows(IllegalArgumentException.class, () -> controller.marcarComoTratada(999));
    }

    @Test
    void reservasDoClienteParaEscolher() {
        entrarComo(Perfil.RECECIONISTA);

        assertEquals(1, controller.reservasDoCliente(maria.getId()).size());
        assertTrue(controller.reservasDoCliente(rui.getId()).isEmpty());
    }
}
