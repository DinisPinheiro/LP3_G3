package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Equipamento;
import com.hotel4you.hotel4you.Model.ProdutoQuarto;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.Vista;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persistência de {@link Quarto} (S7-04): inserir, obter, atualizar, listar e eliminar no {@link QuartoDAOSQL},
 * incluindo os equipamentos e os produtos do stock que o quarto tem.
 */
class QuartoDAOSQLTest extends PersistenciaBase {

    private static void assertMesmoQuarto(Quarto esperado, Quarto obtido) {
        assertEquals(esperado.getId(), obtido.getId());
        assertEquals(esperado.getNumero(), obtido.getNumero());
        assertEquals(esperado.getPiso(), obtido.getPiso());
        assertEquals(esperado.getLocal(), obtido.getLocal());
        assertEquals(esperado.getTipo(), obtido.getTipo());
        assertValor(esperado.getPrecoBase().toPlainString(), obtido.getPrecoBase());
        assertEquals(esperado.getVista(), obtido.getVista());
        assertEquals(esperado.isAtivo(), obtido.isAtivo());
        assertEquals(esperado.isPrecoPersonalizado(), obtido.isPrecoPersonalizado());
        assertEquals(esperado.isEquipamentosPersonalizados(), obtido.isEquipamentosPersonalizados());
    }

    private Quarto novoQuarto(int numero, TipoQuarto tipo, Vista vista, boolean ativo) {
        return new Quarto(0, numero, numero / 100, "Ala nascente", tipo, new BigDecimal("95.50"), vista, ativo);
    }

    @Test
    void inserirGuardaOQuartoEAtribuiOIdGeradoPelaBaseDeDados() {
        Quarto q201 = quartoDAO.inserir(novoQuarto(201, TipoQuarto.INDIVIDUAL, Vista.MAR, true));
        Quarto q302 = quartoDAO.inserir(novoQuarto(302, TipoQuarto.FAMILIA, Vista.NENHUMA, false));

        assertTrue(q201.getId() > 0);
        assertTrue(q302.getId() > q201.getId());
        assertMesmoQuarto(q201, quartoDAO.procurarPorId(q201.getId()).orElseThrow());
        assertMesmoQuarto(q302, quartoDAO.procurarPorId(q302.getId()).orElseThrow());
    }

    @Test
    void obterPorIdEPorNumeroDevolvemOMesmoQuarto() {
        Quarto q = quartoDAO.inserir(novoQuarto(210, TipoQuarto.DUPLO, Vista.MONTANHA, true));

        assertMesmoQuarto(q, quartoDAO.procurarPorId(q.getId()).orElseThrow());
        assertMesmoQuarto(q, quartoDAO.procurarPorNumero(210).orElseThrow());
    }

    @Test
    void obterQuartoQueNaoExisteDevolveVazio() {
        guardarQuarto(201, TipoQuarto.DUPLO);

        assertTrue(quartoDAO.procurarPorId(999).isEmpty());
        assertTrue(quartoDAO.procurarPorNumero(399).isEmpty());
    }

    @Test
    void obterQuartoTrazOSuplementoDaVistaEmVigor() throws SQLException {
        Quarto q = quartoDAO.inserir(novoQuarto(201, TipoQuarto.DUPLO, Vista.MAR, true));
        bd.executar("UPDATE dbo.SuplementoVista SET Valor = 12.50 WHERE Vista = 'MAR'");

        Quarto lido = quartoDAO.procurarPorId(q.getId()).orElseThrow();

        assertValor("12.50", lido.getSuplementoVista());
        assertValor("108.00", lido.precoNoite());
    }

    @Test
    void atualizarGuardaOsNovosDadosSemMudarOsOutrosQuartos() {
        Quarto q201 = guardarQuarto(201, TipoQuarto.INDIVIDUAL);
        Quarto q202 = guardarQuarto(202, TipoQuarto.DUPLO);

        q201.setLocal("Ala sul");
        q201.setTipo(TipoQuarto.FAMILIA);
        q201.setPrecoBase(new BigDecimal("140.00"));
        q201.setVista(Vista.MAR);
        q201.setAtivo(false);
        q201.setPrecoPersonalizado(false);
        q201.setEquipamentosPersonalizados(false);
        quartoDAO.atualizar(q201);

        assertMesmoQuarto(q201, quartoDAO.procurarPorId(q201.getId()).orElseThrow());
        assertEquals(TipoQuarto.DUPLO, quartoDAO.procurarPorId(q202.getId()).orElseThrow().getTipo());
        assertEquals("Ala poente", quartoDAO.procurarPorId(q202.getId()).orElseThrow().getLocal());
    }

    @Test
    void listarTodosDevolveTodosOsQuartosOrdenadosPeloNumero() {
        Quarto q302 = guardarQuarto(302, TipoQuarto.DUPLO);
        Quarto q201 = guardarQuarto(201, TipoQuarto.INDIVIDUAL);
        Quarto q210 = guardarQuarto(210, TipoQuarto.FAMILIA);

        List<Quarto> lista = quartoDAO.listarTodos();

        assertEquals(3, lista.size());
        assertMesmoQuarto(q201, lista.get(0));
        assertMesmoQuarto(q210, lista.get(1));
        assertMesmoQuarto(q302, lista.get(2));
    }

    @Test
    void listarSemQuartosDevolveListaVazia() {
        assertTrue(quartoDAO.listarTodos().isEmpty());
        assertTrue(quartoDAO.listarAtivos().isEmpty());
    }

    @Test
    void listarAtivosNaoTrazOsQuartosDesativados() {
        Quarto ativo = guardarQuarto(201, TipoQuarto.DUPLO);
        Quarto inativo = quartoDAO.inserir(novoQuarto(202, TipoQuarto.DUPLO, Vista.NENHUMA, false));

        List<Quarto> ativos = quartoDAO.listarAtivos();

        assertEquals(1, ativos.size());
        assertEquals(ativo.getId(), ativos.get(0).getId());
        assertEquals(2, quartoDAO.listarTodos().size());
        assertFalse(quartoDAO.procurarPorId(inativo.getId()).orElseThrow().isAtivo());
    }

    @Test
    void eliminarApagaSoOQuartoEscolhido() {
        Quarto q201 = guardarQuarto(201, TipoQuarto.DUPLO);
        Quarto q202 = guardarQuarto(202, TipoQuarto.DUPLO);

        quartoDAO.remover(q201.getId());

        assertTrue(quartoDAO.procurarPorId(q201.getId()).isEmpty());
        assertEquals(1, quartoDAO.listarTodos().size());
        assertMesmoQuarto(q202, quartoDAO.listarTodos().get(0));
    }

    // ---- equipamentos e produtos ----------------------------------------------------------------------

    @Test
    void equipamentosDoQuartoSaoGuardadosELidosOrdenadosPeloNome() {
        Equipamento wifi = equipamentoDAO.inserir(new Equipamento(0, "Wi-Fi"));
        Equipamento ar = equipamentoDAO.inserir(new Equipamento(0, "Ar condicionado"));
        Quarto q = novoQuarto(201, TipoQuarto.DUPLO, Vista.NENHUMA, true);
        q.adicionarEquipamento(wifi);
        q.adicionarEquipamento(ar);

        quartoDAO.inserir(q);

        List<Equipamento> lidos = quartoDAO.procurarPorId(q.getId()).orElseThrow().getEquipamentos();
        assertEquals(List.of("Ar condicionado", "Wi-Fi"), lidos.stream().map(Equipamento::getNome).toList());
        assertEquals(ar.getId(), lidos.get(0).getId());
    }

    @Test
    void atualizarSubstituiOsEquipamentosDoQuarto() {
        Equipamento wifi = equipamentoDAO.inserir(new Equipamento(0, "Wi-Fi"));
        Equipamento tv = equipamentoDAO.inserir(new Equipamento(0, "Televisão"));
        Quarto q = novoQuarto(201, TipoQuarto.DUPLO, Vista.NENHUMA, true);
        q.adicionarEquipamento(wifi);
        quartoDAO.inserir(q);

        q.removerEquipamento(wifi);
        q.adicionarEquipamento(tv);
        quartoDAO.atualizar(q);

        List<Equipamento> lidos = quartoDAO.procurarPorId(q.getId()).orElseThrow().getEquipamentos();
        assertEquals(1, lidos.size());
        assertEquals("Televisão", lidos.get(0).getNome());
    }

    @Test
    void equipamentoQueNaoEstaNoCatalogoNaoEAceiteENadaEGuardado() {
        Quarto q = novoQuarto(201, TipoQuarto.DUPLO, Vista.NENHUMA, true);
        q.adicionarEquipamento(new Equipamento(0, "Jacuzzi"));

        assertThrows(DAOException.class, () -> quartoDAO.inserir(q));

        assertTrue(quartoDAO.listarTodos().isEmpty());
    }

    @Test
    void produtosDoStockSaoGuardadosComAQuantidade() throws SQLException {
        Artigo toalhas = guardarArtigo("Toalhas", 40);
        Quarto q = novoQuarto(201, TipoQuarto.DUPLO, Vista.NENHUMA, true);
        q.definirProduto(new ProdutoQuarto(toalhas, 3));

        quartoDAO.inserir(q);

        List<ProdutoQuarto> produtos = quartoDAO.procurarPorId(q.getId()).orElseThrow().getProdutos();
        assertEquals(1, produtos.size());
        assertEquals("Toalhas", produtos.get(0).getArtigo().getNome());
        assertEquals(3, produtos.get(0).getQuantidade());
    }

    // ---- erros ----------------------------------------------------------------------------------------

    @Test
    void numeroRepetidoNaoEGuardadoEDaMensagemClara() {
        guardarQuarto(201, TipoQuarto.DUPLO);

        DAOException erro = assertThrows(DAOException.class,
                () -> quartoDAO.inserir(novoQuarto(201, TipoQuarto.FAMILIA, Vista.NENHUMA, true)));

        assertTrue(erro.getMessage().contains("Já existe o quarto número 201"));
        assertEquals(1, quartoDAO.listarTodos().size());
    }

    @Test
    void atualizarEEliminarUmQuartoQueNaoExisteFalham() {
        assertThrows(DAOException.class, () -> quartoDAO.atualizar(
                new Quarto(99, 299, 2, "Ala", TipoQuarto.DUPLO, BigDecimal.TEN, Vista.NENHUMA, true)));
        assertThrows(DAOException.class, () -> quartoDAO.remover(99));
    }

    @Test
    void quartoComReservasNaoSePodeEliminarEFicaIntacto() {
        Quarto q = guardarQuarto(201, TipoQuarto.DUPLO);
        Cliente cliente = guardarCliente("Maria Silva", "PT1");
        LocalDate entrada = LocalDate.now().plusDays(3);
        reservaDAO.inserir(new Reserva(0, cliente, q, entrada, entrada.plusDays(2)));

        DAOException erro = assertThrows(DAOException.class, () -> quartoDAO.remover(q.getId()));

        assertTrue(erro.getMessage().contains("reservas associadas"));
        assertMesmoQuarto(q, quartoDAO.procurarPorId(q.getId()).orElseThrow());
    }

    // ---- disponibilidade ------------------------------------------------------------------------------

    @Test
    void listarDisponiveisExcluiQuartosOcupadosInativosEDeOutroTipo() {
        Quarto livre = guardarQuarto(201, TipoQuarto.DUPLO);
        Quarto ocupado = guardarQuarto(202, TipoQuarto.DUPLO);
        quartoDAO.inserir(novoQuarto(203, TipoQuarto.DUPLO, Vista.NENHUMA, false));
        guardarQuarto(204, TipoQuarto.INDIVIDUAL);
        Cliente cliente = guardarCliente("Maria Silva", "PT1");
        LocalDate entrada = LocalDate.now().plusDays(10);
        reservaDAO.inserir(new Reserva(0, cliente, ocupado, entrada, entrada.plusDays(3)));

        List<Quarto> disponiveis = quartoDAO.listarDisponiveis(TipoQuarto.DUPLO, entrada.plusDays(1),
                entrada.plusDays(2));

        assertEquals(1, disponiveis.size());
        assertEquals(livre.getId(), disponiveis.get(0).getId());
        // Sem filtro de tipo aparecem também os individuais.
        assertEquals(2, quartoDAO.listarDisponiveis(null, entrada.plusDays(1), entrada.plusDays(2)).size());
    }

    @Test
    void listarDisponiveisComDatasInvalidasFalha() {
        LocalDate hoje = LocalDate.now();

        assertThrows(IllegalArgumentException.class, () -> quartoDAO.listarDisponiveis(null, hoje, hoje));
        assertThrows(IllegalArgumentException.class, () -> quartoDAO.listarDisponiveis(null, null, hoje));
    }
}
