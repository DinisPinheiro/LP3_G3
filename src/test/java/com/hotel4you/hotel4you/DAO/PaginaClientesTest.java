package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Pagina;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** S7-05: a pesquisa de clientes conta e lê a página de uma só vez ({@link ClienteDAO#lerPagina}). */
class PaginaClientesTest {

    @Test
    void paginaPedidaFicaEntreAPrimeiraEAUltima() {
        assertEquals(0, ClienteDAO.numeroValido(-3, 10, 25));
        assertEquals(1, ClienteDAO.numeroValido(1, 10, 25));
        assertEquals(2, ClienteDAO.numeroValido(9, 10, 25));
        assertEquals(0, ClienteDAO.numeroValido(4, 10, 0));
    }

    @Test
    void lerPaginaDevolveOTotalDaPesquisaEAPaginaCerta() {
        ClienteDAO dao = new ClienteDAOMemoria();
        for (int i = 1; i <= 12; i++) {
            dao.inserir(new Cliente(0, String.format("Cliente %02d", i), String.valueOf(100000000 + i), ""));
        }

        Pagina<Cliente> pagina = dao.lerPagina("cliente", 1, 5);
        assertEquals(12, pagina.total());
        assertEquals(1, pagina.numero());
        assertEquals("Cliente 06", pagina.itens().get(0).getNome());

        // Se a página já não existe, devolve a última.
        assertEquals(2, dao.lerPagina("", 7, 5).numero());
        assertEquals(0, dao.lerPagina("ninguém", 0, 5).total());
    }
}
