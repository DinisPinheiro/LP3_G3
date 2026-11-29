package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.ConsumoServico;
import com.hotel4you.hotel4you.Model.ProdutoReserva;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.enums.EstadoReserva;
import com.hotel4you.hotel4you.Model.enums.TipoCobranca;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.TipoServico;
import com.hotel4you.hotel4you.Model.enums.Vista;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persistência de {@link Reserva} (S7-04): inserir, obter, atualizar, listar e eliminar no
 * {@link ReservaDAOSQL}, com os serviços, os produtos e os preços guardados na reserva.
 * O check-in e o check-out estão em {@link CheckInCheckOutPersistenciaTest}.
 */
class ReservaDAOSQLTest extends PersistenciaBase {

    private static final LocalDate ENTRADA = LocalDate.now().plusDays(10);

    private Cliente maria;
    private Cliente rui;
    private Quarto q201;
    private Quarto q202;

    @BeforeEach
    void guardarClientesEQuartos() {
        maria = guardarCliente("Maria Silva", "PT1");
        rui = guardarCliente("Rui Costa", "PT2");
        q201 = quartoDAO.inserir(new Quarto(0, 201, 2, "Ala poente", TipoQuarto.DUPLO, new BigDecimal("80.00"),
                Vista.NENHUMA, true));
        q202 = guardarQuarto(202, TipoQuarto.DUPLO);
    }

    private static void assertMesmaReserva(Reserva esperada, Reserva obtida) {
        assertEquals(esperada.getId(), obtida.getId());
        assertEquals(esperada.getCliente().getId(), obtida.getCliente().getId());
        assertEquals(esperada.getCliente().getNome(), obtida.getCliente().getNome());
        assertEquals(esperada.getQuarto().getId(), obtida.getQuarto().getId());
        assertEquals(esperada.getQuarto().getNumero(), obtida.getQuarto().getNumero());
        assertEquals(esperada.getDataEntrada(), obtida.getDataEntrada());
        assertEquals(esperada.getDataSaida(), obtida.getDataSaida());
        assertEquals(esperada.getEstado(), obtida.getEstado());
        assertValor(esperada.getPrecoBaseNoite().toPlainString(), obtida.getPrecoBaseNoite());
        assertValor(esperada.getValorVistaNoite().toPlainString(), obtida.getValorVistaNoite());
        assertEquals(esperada.getConsumos().size(), obtida.getConsumos().size());
        assertEquals(esperada.getProdutos().size(), obtida.getProdutos().size());
        assertEquals(0, esperada.calcularTotal().compareTo(obtida.calcularTotal()));
    }

    private Reserva guardar(Cliente cliente, Quarto quarto, int diasAteEntrada, int noites) {
        LocalDate entrada = LocalDate.now().plusDays(diasAteEntrada);
        return reservaDAO.inserir(new Reserva(0, cliente, quarto, entrada, entrada.plusDays(noites)));
    }

    @Test
    void inserirGuardaAReservaEAtribuiOIdGeradoPelaBaseDeDados() {
        Reserva a = reservaDAO.inserir(new Reserva(0, maria, q201, ENTRADA, ENTRADA.plusDays(2)));
        Reserva b = reservaDAO.inserir(new Reserva(0, rui, q202, ENTRADA, ENTRADA.plusDays(3)));

        assertTrue(a.getId() > 0);
        assertTrue(b.getId() > a.getId());
        assertMesmaReserva(a, reservaDAO.procurarPorId(a.getId()).orElseThrow());
        assertMesmaReserva(b, reservaDAO.procurarPorId(b.getId()).orElseThrow());
    }

    @Test
    void reservaNovaFicaPendenteSemCartaoNemDatasDeCheckInOuOut() {
        Reserva r = reservaDAO.inserir(new Reserva(0, maria, q201, ENTRADA, ENTRADA.plusDays(2)));

        Reserva lida = reservaDAO.procurarPorId(r.getId()).orElseThrow();

        assertEquals(EstadoReserva.PENDENTE, lida.getEstado());
        assertNull(lida.getCartao());
        assertNull(lida.getDataCheckIn());
        assertNull(lida.getDataCheckOut());
    }

    @Test
    void reservaGuardaOsPrecosDaNoiteTalComoEstavamNaAlturaDaReserva() {
        Quarto comVista = quartoDAO.inserir(new Quarto(0, 203, 2, "Ala sul", TipoQuarto.DUPLO,
                new BigDecimal("100.00"), Vista.MAR, true));
        Reserva r = reservaDAO.inserir(new Reserva(0, maria, comVista, ENTRADA, ENTRADA.plusDays(2)));

        // O gestor muda o preço e a vista depois da reserva: a reserva não muda.
        comVista.setPrecoBase(new BigDecimal("200.00"));
        comVista.setVista(Vista.NENHUMA);
        quartoDAO.atualizar(comVista);

        Reserva lida = reservaDAO.procurarPorId(r.getId()).orElseThrow();
        assertValor("100.00", lida.getPrecoBaseNoite());
        assertMesmaReserva(r, lida);
    }

    @Test
    void obterReservaQueNaoExisteDevolveVazio() {
        guardar(maria, q201, 10, 2);

        assertTrue(reservaDAO.procurarPorId(999).isEmpty());
    }

    @Test
    void reservaGuardaOsServicosConsumidosComOValorDaAltura() {
        Servico spa = servicoDAO.inserir(new Servico(0, TipoServico.SERVICO, "Spa", "Bem-estar", "",
                new BigDecimal("30.00"), TipoCobranca.POR_UNIDADE, true));
        Servico agua = servicoDAO.inserir(new Servico(0, TipoServico.EXTRA, "Água", "Minibar", "",
                new BigDecimal("3.00"), TipoCobranca.POR_NOITE, true));
        Reserva r = reservaDAO.inserir(new Reserva(0, maria, q201, ENTRADA, ENTRADA.plusDays(2),
                List.of(new ConsumoServico(spa, 2, ENTRADA), new ConsumoServico(agua, 1, ENTRADA)), List.of()));

        spa.setValor(new BigDecimal("99.00"));
        servicoDAO.atualizar(spa);

        Reserva lida = reservaDAO.procurarPorId(r.getId()).orElseThrow();
        assertEquals(2, lida.getConsumos().size());
        assertEquals("Spa", lida.getConsumos().get(0).getServico().getNome());
        assertEquals(2, lida.getConsumos().get(0).getQuantidade());
        assertValor("30.00", lida.getConsumos().get(0).getValorUnitario());
        assertEquals(TipoCobranca.POR_NOITE, lida.getConsumos().get(1).getCobranca());
        // 2 noites x 80 + 2 x 30 + 1 x 3 x 2 noites
        assertValor("226.00", lida.calcularTotal());
        assertMesmaReserva(r, lida);
    }

    @Test
    void reservaGuardaOsProdutosDoStock() throws SQLException {
        Artigo toalhas = guardarArtigo("Toalhas", 10);
        Reserva r = reservaDAO.inserir(new Reserva(0, maria, q201, ENTRADA, ENTRADA.plusDays(2), List.of(),
                List.of(new ProdutoReserva(toalhas, 4))));

        Reserva lida = reservaDAO.procurarPorId(r.getId()).orElseThrow();

        assertEquals(1, lida.getProdutos().size());
        assertEquals("Toalhas", lida.getProdutos().get(0).getArtigo().getNome());
        assertEquals(4, lida.getProdutos().get(0).getQuantidade());
        // S7-01: o stock só baixa no check-in; uma reserva pendente guarda os extras mas não os tira do disponível
        assertEquals(10, artigo("Toalhas").getQuantidadeDisponivel());
    }

    @Test
    void atualizarGuardaOEstadoSemMudarAsOutrasReservas() {
        Reserva a = guardar(maria, q201, 10, 2);
        Reserva b = guardar(rui, q202, 10, 2);

        a.cancelar();
        reservaDAO.atualizar(a);

        assertEquals(EstadoReserva.CANCELADA, reservaDAO.procurarPorId(a.getId()).orElseThrow().getEstado());
        assertEquals(EstadoReserva.PENDENTE, reservaDAO.procurarPorId(b.getId()).orElseThrow().getEstado());
    }

    @Test
    void listarTodosDevolveTodasAsReservasDasMaisRecentesParaAsMaisAntigas() {
        Reserva proxima = guardar(maria, q201, 5, 1);
        Reserva distante = guardar(rui, q202, 30, 1);
        Reserva meio = guardar(maria, q202, 15, 1);

        List<Reserva> lista = reservaDAO.listarTodos();

        assertEquals(3, lista.size());
        assertMesmaReserva(distante, lista.get(0));
        assertMesmaReserva(meio, lista.get(1));
        assertMesmaReserva(proxima, lista.get(2));
    }

    @Test
    void listarSemReservasDevolveListaVazia() {
        assertTrue(reservaDAO.listarTodos().isEmpty());
        assertTrue(reservaDAO.listarPorCliente(maria.getId()).isEmpty());
    }

    @Test
    void listarPorClienteDevolveSoAsReservasDesseCliente() {
        Reserva daMaria1 = guardar(maria, q201, 5, 1);
        Reserva daMaria2 = guardar(maria, q201, 20, 1);
        guardar(rui, q202, 5, 1);

        List<Reserva> lista = reservaDAO.listarPorCliente(maria.getId());

        assertEquals(2, lista.size());
        assertMesmaReserva(daMaria2, lista.get(0));
        assertMesmaReserva(daMaria1, lista.get(1));
    }

    @Test
    void listarPorEstadosPagina() {
        guardar(maria, q201, 5, 1);
        guardar(maria, q201, 10, 1);
        Reserva cancelada = guardar(rui, q202, 5, 1);
        cancelada.cancelar();
        reservaDAO.atualizar(cancelada);

        List<EstadoReserva> pendentes = List.of(EstadoReserva.PENDENTE);

        assertEquals(2, reservaDAO.contarPorEstados(pendentes));
        assertEquals(1, reservaDAO.contarPorEstados(List.of(EstadoReserva.CANCELADA)));
        assertEquals(3, reservaDAO.contarPorEstados(List.of(EstadoReserva.PENDENTE, EstadoReserva.CANCELADA)));
        assertEquals(1, reservaDAO.listarPorEstados(pendentes, 1, 1).size());
        assertEquals(1, reservaDAO.listarPorEstados(pendentes, 2, 1).size());
        assertTrue(reservaDAO.listarPorEstados(pendentes, 3, 1).isEmpty());
    }

    @Test
    void eliminarApagaSoAReservaEscolhidaComOsSeusServicos() throws SQLException {
        Servico spa = servicoDAO.inserir(new Servico(0, "Spa", "Bem-estar", new BigDecimal("30.00")));
        Reserva a = reservaDAO.inserir(new Reserva(0, maria, q201, ENTRADA, ENTRADA.plusDays(2),
                List.of(new ConsumoServico(spa, 1, ENTRADA)), List.of()));
        Reserva b = guardar(rui, q202, 10, 2);

        reservaDAO.remover(a.getId());

        assertTrue(reservaDAO.procurarPorId(a.getId()).isEmpty());
        assertEquals(1, reservaDAO.listarTodos().size());
        assertMesmaReserva(b, reservaDAO.listarTodos().get(0));
        // O serviço do catálogo continua guardado e já pode ser apagado, porque já ninguém o usa.
        servicoDAO.remover(spa.getId());
    }

    // ---- disponibilidade e datas -----------------------------------------------------------------------

    @Test
    void existeSobreposicaoSoParaOMesmoQuartoComDatasQueSeCruzam() {
        Reserva r = guardar(maria, q201, 10, 3);
        LocalDate entrada = r.getDataEntrada();
        LocalDate saida = r.getDataSaida();

        assertTrue(reservaDAO.existeSobreposicao(q201.getId(), entrada.plusDays(1), saida.plusDays(1)));
        assertTrue(reservaDAO.existeSobreposicao(q201.getId(), entrada.minusDays(1), entrada.plusDays(1)));
        // O dia de saída de uma reserva é o dia de entrada da seguinte: não há sobreposição.
        assertFalse(reservaDAO.existeSobreposicao(q201.getId(), saida, saida.plusDays(2)));
        assertFalse(reservaDAO.existeSobreposicao(q201.getId(), entrada.minusDays(2), entrada));
        assertFalse(reservaDAO.existeSobreposicao(q202.getId(), entrada, saida));
        // Ignorando a própria reserva (edição de datas) já não há conflito.
        assertFalse(reservaDAO.existeSobreposicao(q201.getId(), entrada, saida, r.getId()));
    }

    @Test
    void reservaCanceladaOuComCheckOutNaoOcupaOQuarto() {
        Reserva r = guardar(maria, q201, 10, 3);
        r.cancelar();
        reservaDAO.atualizar(r);

        assertFalse(reservaDAO.existeSobreposicao(q201.getId(), r.getDataEntrada(), r.getDataSaida()));
        reservaDAO.inserir(new Reserva(0, rui, q201, r.getDataEntrada(), r.getDataSaida()));
    }

    @Test
    void naoSeGuardaUmaReservaQueSeCruzaComOutraNoMesmoQuarto() {
        Reserva existente = guardar(maria, q201, 10, 3);

        DAOException erro = assertThrows(DAOException.class, () -> reservaDAO.inserir(
                new Reserva(0, rui, q201, existente.getDataEntrada().plusDays(1),
                        existente.getDataSaida().plusDays(2))));

        assertTrue(erro.getMessage().contains("já está reservado"));
        assertEquals(1, reservaDAO.listarTodos().size());
    }

    @Test
    void atualizarDatasGuardaAsNovasDatasEORecalculaOTotal() {
        Reserva r = guardar(maria, q201, 10, 2);
        LocalDate novaEntrada = r.getDataEntrada().plusDays(1);
        LocalDate novaSaida = novaEntrada.plusDays(4);

        r.alterarDatas(novaEntrada, novaSaida, (idQuarto, entrada, saida, ignorada) -> false);
        reservaDAO.atualizarDatas(r);

        Reserva lida = reservaDAO.procurarPorId(r.getId()).orElseThrow();
        assertEquals(novaEntrada, lida.getDataEntrada());
        assertEquals(novaSaida, lida.getDataSaida());
        assertValor("320.00", lida.calcularTotal());
    }

    @Test
    void atualizarDatasParaDatasOcupadasFalhaENadaMuda() {
        Reserva a = guardar(maria, q201, 10, 2);
        Reserva b = guardar(rui, q201, 20, 2);
        LocalDate entradaOriginal = b.getDataEntrada();

        b.alterarDatas(a.getDataEntrada(), a.getDataSaida(), (idQuarto, entrada, saida, ignorada) -> false);

        assertThrows(DAOException.class, () -> reservaDAO.atualizarDatas(b));
        assertEquals(entradaOriginal, reservaDAO.procurarPorId(b.getId()).orElseThrow().getDataEntrada());
    }

    // ---- erros ----------------------------------------------------------------------------------------

    @Test
    void reservaSemClienteOuQuartoGuardadosNaoEAceite() {
        Cliente porGuardar = new Cliente(0, "Sem Id", "PT9", "");

        assertThrows(DAOException.class,
                () -> reservaDAO.inserir(new Reserva(0, porGuardar, q201, ENTRADA, ENTRADA.plusDays(1))));
        assertTrue(reservaDAO.listarTodos().isEmpty());
    }

    @Test
    void atualizarUmaReservaQueNaoExisteFalha() {
        Reserva fantasma = new Reserva(99, maria, q201, ENTRADA, ENTRADA.plusDays(1));

        assertThrows(DAOException.class, () -> reservaDAO.atualizar(fantasma));
    }

    @Test
    void eliminarUmaReservaQueNaoExisteFalha() {
        assertThrows(DAOException.class, () -> reservaDAO.remover(99));
    }

    @Test
    void reservaPendenteComMaisProdutosDoQueOStockEGuardadaPoisOStockSoSeVerificaNoCheckIn() throws SQLException {
        Artigo toalhas = guardarArtigo("Toalhas", 3);

        Reserva r = reservaDAO.inserir(new Reserva(0, maria, q201, ENTRADA, ENTRADA.plusDays(2), List.of(),
                List.of(new ProdutoReserva(toalhas, 5))));

        // S7-01: pendente não usa stock; a falta de stock só é recusada no check-in
        // (ver CheckInCheckOutPersistenciaTest.checkInSemStockSuficienteNaoMudaNada)
        assertEquals(1, reservaDAO.listarTodos().size());
        assertEquals(5, reservaDAO.procurarPorId(r.getId()).orElseThrow().getProdutos().get(0).getQuantidade());
        assertEquals(3, artigo("Toalhas").getQuantidadeDisponivel());
    }
}
