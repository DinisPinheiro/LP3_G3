package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.enums.TipoCobranca;
import com.hotel4you.hotel4you.Model.enums.TipoServico;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * S8-05: gravar um serviço fica guardado à primeira, com todos os dados (incluindo o produto do stock e o local
 * ligados), aparece logo na lista e as listas vêm ordenadas.
 */
class ServicoGravacaoDAOSQLTest extends PersistenciaBase {

    private final PassagemDAO passagemDAO = new PassagemDAOSQL();

    private static Servico novo(String nome, TipoServico tipo, String categoria) {
        return new Servico(0, tipo, nome, categoria, "", new BigDecimal("12.50"), TipoCobranca.POR_UNIDADE, true);
    }

    @Test
    void servicoGravadoUmaSoVezFicaNaListaComTodosOsDados() throws SQLException {
        Artigo agua = guardarArtigo("Agua 50cl", 30);
        LocalHotel padel = passagemDAO.inserirLocal(new LocalHotel(0, "CAMPO_DE_PADEL", "Campo de padel", 1, true));
        Servico aluguer = novo("Aluguer do campo", TipoServico.SERVICO, "Desporto");
        aluguer.ligarProduto(agua, 2);
        aluguer.ligarLocal(padel);

        servicoDAO.inserir(aluguer);

        assertTrue(aluguer.getId() > 0);
        List<Servico> lista = servicoDAO.listarTodos();
        assertEquals(1, lista.size());
        Servico guardado = lista.get(0);
        assertEquals(aluguer.getId(), guardado.getId());
        assertEquals("Aluguer do campo", guardado.getNome());
        assertEquals("Desporto", guardado.getCategoria());
        assertValor("12.50", guardado.getValor());
        assertTrue(guardado.isAtivo());
        assertTrue(guardado.temProduto());
        assertEquals(agua.getId(), guardado.getProduto().getId());
        assertEquals(2, guardado.getQuantidadeProduto());
        assertEquals("CAMPO_DE_PADEL", guardado.getLocal().getCodigo());
    }

    @Test
    void servicoRecemGravadoApareceNaListaDosAtivos() {
        Servico spa = servicoDAO.inserir(novo("Spa", TipoServico.SERVICO, "Bem-estar"));

        assertEquals(List.of(spa.getId()), servicoDAO.listarAtivos().stream().map(Servico::getId).toList());
    }

    @Test
    void listasDeServicosVemOrdenadasPorTipoCategoriaENome() {
        servicoDAO.inserir(novo("Spa", TipoServico.SERVICO, "Bem-estar"));
        servicoDAO.inserir(novo("Cerveja", TipoServico.EXTRA, "Minibar"));
        servicoDAO.inserir(novo("Batatas", TipoServico.EXTRA, "Snacks"));
        servicoDAO.inserir(novo("Aula de yoga", TipoServico.SERVICO, "Bem-estar"));
        servicoDAO.inserir(novo("Agua", TipoServico.EXTRA, "Minibar"));

        List<String> esperada = List.of("Agua", "Cerveja", "Batatas", "Aula de yoga", "Spa");

        assertEquals(esperada, servicoDAO.listarTodos().stream().map(Servico::getNome).toList());
        assertEquals(esperada, servicoDAO.listarAtivos().stream().map(Servico::getNome).toList());
    }
}
