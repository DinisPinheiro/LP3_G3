package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.DAO.PassagemDAOMemoria;
import com.hotel4you.hotel4you.Model.enums.TipoCobranca;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.TipoServico;
import com.hotel4you.hotel4you.Model.enums.Vista;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Testes unitários do acesso por serviço (locais ligados a serviços): o cartão de um cliente só abre um local
 * que exige serviço se a reserva tiver um serviço ligado a esse local, também nos locais criados pelo gestor
 * (por exemplo, o campo de padel).
 */
class PoliticaAcessoServicoLocalTest {

    private LocalHotel padel;
    private Servico servicoPadel;
    private Quarto quarto202;
    private CartaoMagnetico cartao;
    private Reserva reserva;

    @BeforeEach
    void preparar() {
        padel = new LocalHotel(9, "CAMPO_DE_PADEL", "Campo de padel", 1, true);
        servicoPadel = servico("Aluguer do campo (hora)");
        servicoPadel.ligarLocal(padel);
        quarto202 = new Quarto(1, 202, 2, "", TipoQuarto.DUPLO, new BigDecimal("80.00"), Vista.MAR, true);
        cartao = new CartaoMagnetico(1, 1001, false, true);
        reserva = reservaEmCheckIn(cartao);
    }

    @Test
    void clienteComOServicoLigadoAoLocalEntra() {
        reserva.adicionarConsumo(consumo(servicoPadel));

        assertTrue(PoliticaAcesso.paraCliente(cartao, reserva, padel, null).permitido());
    }

    @Test
    void clienteSemOServicoNaReservaNaoEntra() {
        PoliticaAcesso.Decisao decisao = PoliticaAcesso.paraCliente(cartao, reserva, padel, null);

        assertFalse(decisao.permitido());
        assertTrue(decisao.motivo().contains("serviços da reserva"));
    }

    @Test
    void servicoLigadoAOutroLocalNaoAbreEste() {
        Servico sauna = servico("Sauna");
        sauna.ligarLocal(new LocalHotel(10, "SAUNA", "Sauna", 1, true));
        reserva.adicionarConsumo(consumo(sauna));

        assertFalse(PoliticaAcesso.paraCliente(cartao, reserva, padel, null).permitido());
    }

    @Test
    void servicoLigadoAUmLocalNaoAbreOutroPeloNome() {
        // O nome fala da piscina, mas o gestor ligou o serviço ao padel: vale o local ligado.
        Servico piscinaVip = servico("Piscina VIP");
        piscinaVip.ligarLocal(padel);
        reserva.adicionarConsumo(consumo(piscinaVip));

        assertTrue(PoliticaAcesso.paraCliente(cartao, reserva, padel, null).permitido());
        assertFalse(PoliticaAcesso.paraCliente(cartao, reserva, PassagemDAOMemoria.local(LocalHotel.PISCINA), null).permitido());
    }

    @Test
    void servicoAntigoSemLocalContinuaAAbrirOLocalPeloNome() {
        reserva.adicionarConsumo(consumo(servico("Jantar no restaurante")));

        assertTrue(PoliticaAcesso.paraCliente(cartao, reserva, PassagemDAOMemoria.local(LocalHotel.RESTAURANTE), null).permitido());
    }

    @Test
    void servicoSemLocalNaoAbreOLocalNovo() {
        reserva.adicionarConsumo(consumo(servico("Aluguer do campo (hora)")));

        assertFalse(PoliticaAcesso.paraCliente(cartao, reserva, padel, null).permitido());
    }

    @Test
    void oServicoDaOAcessoMesmoNumPisoQueOCartaoDeClienteNaoAbre() {
        LocalHotel campoNaRececao = new LocalHotel(11, "CAMPO_EXTERIOR", "Campo exterior", 0, true);
        Servico servico = servico("Campo exterior (hora)");
        servico.ligarLocal(campoNaRececao);

        assertFalse(PoliticaAcesso.paraCliente(cartao, reserva, campoNaRececao, null).permitido());

        reserva.adicionarConsumo(consumo(servico));

        assertTrue(PoliticaAcesso.paraCliente(cartao, reserva, campoNaRececao, null).permitido());
    }

    @Test
    void localQueNaoExigeServicoNaoPrecisaDeServicoMasRespeitaOPiso() {
        LocalHotel miradouro = new LocalHotel(12, "MIRADOURO", "Miradouro", 1, false);
        LocalHotel adega = new LocalHotel(13, "ADEGA", "Adega", -1, false);

        assertTrue(PoliticaAcesso.paraCliente(cartao, reserva, miradouro, null).permitido());
        assertFalse(PoliticaAcesso.paraCliente(cartao, reserva, adega, null).permitido());
    }

    @Test
    void cartaoDesativadoNaoEntraMesmoComOServico() {
        reserva.adicionarConsumo(consumo(servicoPadel));
        cartao.desativar();

        assertFalse(PoliticaAcesso.paraCliente(cartao, reserva, padel, null).permitido());
    }

    @Test
    void semCheckInNaoEntraMesmoComOServico() {
        Reserva pendente = new Reserva(2, new Cliente(1, "Maria", "123456789", ""), quarto202,
                LocalDate.now(), LocalDate.now().plusDays(2));

        assertFalse(PoliticaAcesso.paraCliente(cartao, pendente, padel, null).permitido());
        assertFalse(PoliticaAcesso.paraCliente(cartao, null, padel, null).permitido());
    }

    @Test
    void servicoSoPodeSerLigadoAUmLocalQueNaoSejaOQuarto() {
        Servico servico = servico("Spa");

        assertThrows(IllegalArgumentException.class,
                () -> servico.ligarLocal(PassagemDAOMemoria.local(LocalHotel.QUARTO)));
        assertThrows(IllegalArgumentException.class, () -> servico.ligarLocal(null));
    }

    @Test
    void servicoPodeDeixarDeTerLocal() {
        assertTrue(servicoPadel.temLocal());

        servicoPadel.desligarLocal();

        assertFalse(servicoPadel.temLocal());
        assertNull(servicoPadel.getLocal());
    }

    private Reserva reservaEmCheckIn(CartaoMagnetico doCartao) {
        Reserva nova = new Reserva(1, new Cliente(1, "Maria", "123456789", ""), quarto202,
                LocalDate.now(), LocalDate.now().plusDays(2));
        nova.fazerCheckIn(doCartao);
        return nova;
    }

    private static Servico servico(String nome) {
        return new Servico(0, TipoServico.SERVICO, nome, "", "", new BigDecimal("20.00"),
                TipoCobranca.POR_UNIDADE, true);
    }

    private static ConsumoServico consumo(Servico servico) {
        return new ConsumoServico(servico, 1, LocalDate.now());
    }
}
