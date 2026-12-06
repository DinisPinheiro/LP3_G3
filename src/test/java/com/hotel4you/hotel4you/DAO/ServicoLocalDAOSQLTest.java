package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.*;
import com.hotel4you.hotel4you.Model.enums.TipoCobranca;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.TipoServico;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Persistência da ligação entre serviços e locais ({@code dbo.Servico.IdLocal}): o serviço guarda e devolve o
 * seu local, e as reservas leem-no nos serviços consumidos (é daí que o cartão do cliente ganha acesso).
 */
class ServicoLocalDAOSQLTest extends PersistenciaBase {

    private final PassagemDAO passagemDAO = new PassagemDAOSQL();
    private LocalHotel padel;

    @BeforeEach
    void criarLocal() {
        padel = passagemDAO.inserirLocal(new LocalHotel(0, "CAMPO_DE_PADEL", "Campo de padel", 1, true));
    }

    private Servico novo(String nome) {
        return new Servico(0, TipoServico.SERVICO, nome, "Desporto", "", new BigDecimal("20.00"),
                TipoCobranca.POR_UNIDADE, true);
    }

    @Test
    void servicoGuardaEDevolveOSeuLocal() {
        Servico aluguer = novo("Aluguer do campo");
        aluguer.ligarLocal(padel);
        servicoDAO.inserir(aluguer);

        Servico lido = servicoDAO.procurarPorId(aluguer.getId()).orElseThrow();

        assertTrue(lido.temLocal());
        assertEquals(padel.getId(), lido.getLocal().getId());
        assertEquals("CAMPO_DE_PADEL", lido.getLocal().getCodigo());
        assertEquals("Campo de padel", lido.getLocal().getNome());
        assertEquals(1, lido.getLocal().getPiso());
        assertTrue(lido.getLocal().isExigeServico());
    }

    @Test
    void servicoSemLocalNaoTemLocal() {
        Servico spa = servicoDAO.inserir(novo("Spa"));

        assertFalse(servicoDAO.procurarPorId(spa.getId()).orElseThrow().temLocal());
    }

    @Test
    void atualizarPodeLigarMudarETirarOLocal() {
        Servico aluguer = servicoDAO.inserir(novo("Aluguer do campo"));

        aluguer.ligarLocal(padel);
        servicoDAO.atualizar(aluguer);
        assertEquals("CAMPO_DE_PADEL", servicoDAO.procurarPorId(aluguer.getId()).orElseThrow().getLocal().getCodigo());

        aluguer.ligarLocal(passagemDAO.procurarLocal(LocalHotel.PISCINA).orElseThrow());
        servicoDAO.atualizar(aluguer);
        assertEquals(LocalHotel.PISCINA, servicoDAO.listarTodos().get(0).getLocal().getCodigo());

        aluguer.desligarLocal();
        servicoDAO.atualizar(aluguer);
        assertNull(servicoDAO.procurarPorId(aluguer.getId()).orElseThrow().getLocal());
    }

    @Test
    void listarAtivosTrazOLocalDeCadaServico() {
        Servico aluguer = novo("Aluguer do campo");
        aluguer.ligarLocal(padel);
        servicoDAO.inserir(aluguer);
        servicoDAO.inserir(novo("Spa"));

        List<Servico> ativos = servicoDAO.listarAtivos();

        assertEquals(2, ativos.size());
        assertEquals(1, ativos.stream().filter(Servico::temLocal).count());
    }

    @Test
    void reservaLeOLocalDosServicosConsumidos() {
        Servico aluguer = novo("Aluguer do campo");
        aluguer.ligarLocal(padel);
        servicoDAO.inserir(aluguer);
        Cliente maria = guardarCliente("Maria Silva", "PT1");
        Quarto q202 = guardarQuarto(202, TipoQuarto.DUPLO);
        LocalDate entrada = LocalDate.now().plusDays(10);
        Reserva guardada = reservaDAO.inserir(new Reserva(0, maria, q202, entrada, entrada.plusDays(2),
                List.of(new ConsumoServico(aluguer, 1, entrada)), List.of()));

        Servico consumido = reservaDAO.procurarPorId(guardada.getId()).orElseThrow()
                .getConsumos().get(0).getServico();

        assertEquals("CAMPO_DE_PADEL", consumido.getLocal().getCodigo());
    }
}
