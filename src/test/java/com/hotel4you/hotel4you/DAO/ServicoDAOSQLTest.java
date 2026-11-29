package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.ConsumoServico;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.enums.TipoCobranca;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.TipoServico;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persistência de {@link Servico} (serviços e extras de quarto, S7-04): inserir, obter, atualizar, listar e
 * eliminar no {@link ServicoDAOSQL}.
 */
class ServicoDAOSQLTest extends PersistenciaBase {

    private static void assertMesmoServico(Servico esperado, Servico obtido) {
        assertEquals(esperado.getId(), obtido.getId());
        assertEquals(esperado.getTipo(), obtido.getTipo());
        assertEquals(esperado.getNome(), obtido.getNome());
        assertEquals(esperado.getCategoria(), obtido.getCategoria());
        assertEquals(esperado.getDescricao(), obtido.getDescricao());
        assertValor(esperado.getValor().toPlainString(), obtido.getValor());
        assertEquals(esperado.getCobranca(), obtido.getCobranca());
        assertEquals(esperado.isAtivo(), obtido.isAtivo());
    }

    private Servico novo(String nome, TipoServico tipo, String categoria) {
        return new Servico(0, tipo, nome, categoria, "Descrição de " + nome, new BigDecimal("15.00"),
                TipoCobranca.POR_UNIDADE, true);
    }

    @Test
    void inserirGuardaOServicoEAtribuiOIdGeradoPelaBaseDeDados() {
        Servico spa = servicoDAO.inserir(novo("Spa", TipoServico.SERVICO, "Bem-estar"));
        Servico agua = servicoDAO.inserir(new Servico(0, TipoServico.EXTRA, "Água", "Minibar", "Garrafa 0,5 L",
                new BigDecimal("2.50"), TipoCobranca.POR_NOITE, false));

        assertTrue(spa.getId() > 0);
        assertTrue(agua.getId() > spa.getId());
        assertMesmoServico(spa, servicoDAO.procurarPorId(spa.getId()).orElseThrow());
        assertMesmoServico(agua, servicoDAO.procurarPorId(agua.getId()).orElseThrow());
    }

    @Test
    void obterServicoQueNaoExisteDevolveVazio() {
        servicoDAO.inserir(novo("Spa", TipoServico.SERVICO, "Bem-estar"));

        assertTrue(servicoDAO.procurarPorId(999).isEmpty());
    }

    @Test
    void atualizarGuardaOsNovosDadosSemMudarOsOutrosServicos() {
        Servico spa = servicoDAO.inserir(novo("Spa", TipoServico.SERVICO, "Bem-estar"));
        Servico taxi = servicoDAO.inserir(novo("Táxi", TipoServico.SERVICO, "Transporte"));

        spa.setNome("Spa premium");
        spa.setCategoria("Luxo");
        spa.setDescricao("Massagem de 1 hora");
        spa.setTipo(TipoServico.EXTRA);
        spa.setValor(new BigDecimal("60.00"));
        spa.setCobranca(TipoCobranca.POR_NOITE);
        spa.setAtivo(false);
        servicoDAO.atualizar(spa);

        assertMesmoServico(spa, servicoDAO.procurarPorId(spa.getId()).orElseThrow());
        assertMesmoServico(taxi, servicoDAO.procurarPorId(taxi.getId()).orElseThrow());
    }

    @Test
    void listarTodosDevolveTodosOsServicosEListarAtivosSoOsAtivos() {
        Servico spa = servicoDAO.inserir(novo("Spa", TipoServico.SERVICO, "Bem-estar"));
        Servico inativo = novo("Lavandaria", TipoServico.SERVICO, "Roupa");
        inativo.setAtivo(false);
        servicoDAO.inserir(inativo);
        Servico agua = servicoDAO.inserir(novo("Água", TipoServico.EXTRA, "Minibar"));

        List<Servico> todos = servicoDAO.listarTodos();
        List<Servico> ativos = servicoDAO.listarAtivos();

        assertEquals(3, todos.size());
        assertEquals(2, ativos.size());
        assertTrue(ativos.stream().allMatch(Servico::isAtivo));
        // Ordem: tipo (extras primeiro), categoria, nome.
        assertMesmoServico(agua, ativos.get(0));
        assertMesmoServico(spa, ativos.get(1));
    }

    @Test
    void listarSemServicosDevolveListaVazia() {
        assertTrue(servicoDAO.listarTodos().isEmpty());
        assertTrue(servicoDAO.listarAtivos().isEmpty());
    }

    @Test
    void eliminarApagaSoOServicoEscolhido() {
        Servico spa = servicoDAO.inserir(novo("Spa", TipoServico.SERVICO, "Bem-estar"));
        Servico taxi = servicoDAO.inserir(novo("Táxi", TipoServico.SERVICO, "Transporte"));

        servicoDAO.remover(spa.getId());

        assertTrue(servicoDAO.procurarPorId(spa.getId()).isEmpty());
        assertEquals(1, servicoDAO.listarTodos().size());
        assertMesmoServico(taxi, servicoDAO.listarTodos().get(0));
    }

    // ---- erros ----------------------------------------------------------------------------------------

    @Test
    void nomeRepetidoNaoEGuardadoEDaMensagemClara() {
        servicoDAO.inserir(novo("Spa", TipoServico.SERVICO, "Bem-estar"));

        DAOException erro = assertThrows(DAOException.class,
                () -> servicoDAO.inserir(novo("Spa", TipoServico.EXTRA, "Outra")));

        assertTrue(erro.getMessage().contains("Já existe um serviço ou extra com o nome 'Spa'"));
        assertEquals(1, servicoDAO.listarTodos().size());
    }

    @Test
    void atualizarParaONomeDeOutroServicoFalhaENadaMuda() {
        servicoDAO.inserir(novo("Spa", TipoServico.SERVICO, "Bem-estar"));
        Servico taxi = servicoDAO.inserir(novo("Táxi", TipoServico.SERVICO, "Transporte"));

        taxi.setNome("Spa");
        assertThrows(DAOException.class, () -> servicoDAO.atualizar(taxi));

        assertEquals("Táxi", servicoDAO.procurarPorId(taxi.getId()).orElseThrow().getNome());
    }

    @Test
    void atualizarEEliminarUmServicoQueNaoExisteFalham() {
        assertThrows(DAOException.class, () -> servicoDAO.atualizar(novo("Fantasma", TipoServico.SERVICO, "X")));
        assertThrows(DAOException.class, () -> servicoDAO.remover(99));
    }

    @Test
    void servicoJaUsadoNumaReservaNaoSePodeEliminarEFicaIntacto() {
        Servico spa = servicoDAO.inserir(novo("Spa", TipoServico.SERVICO, "Bem-estar"));
        Cliente cliente = guardarCliente("Maria Silva", "PT1");
        Quarto quarto = guardarQuarto(201, TipoQuarto.DUPLO);
        LocalDate entrada = LocalDate.now().plusDays(3);
        Reserva reserva = new Reserva(0, cliente, quarto, entrada, entrada.plusDays(2),
                List.of(new ConsumoServico(spa, 1, entrada)), List.of());
        reservaDAO.inserir(reserva);

        DAOException erro = assertThrows(DAOException.class, () -> servicoDAO.remover(spa.getId()));

        assertTrue(erro.getMessage().contains("já foi usado em reservas"));
        assertMesmoServico(spa, servicoDAO.procurarPorId(spa.getId()).orElseThrow());
        assertFalse(servicoDAO.listarTodos().isEmpty());
    }
}
