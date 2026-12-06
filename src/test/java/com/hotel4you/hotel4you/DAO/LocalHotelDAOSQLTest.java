package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Model.Passagem;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.enums.TipoCobranca;
import com.hotel4you.hotel4you.Model.enums.TipoServico;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Persistência dos locais criados pelo gestor (locais ligados a serviços): criar, ler, editar e remover no
 * {@link PassagemDAOSQL}, e as chaves estrangeiras que os protegem.
 */
class LocalHotelDAOSQLTest extends PersistenciaBase {

    private final PassagemDAO passagemDAO = new PassagemDAOSQL();

    private LocalHotel padel() {
        return new LocalHotel(0, "CAMPO_DE_PADEL", "Campo de padel", 1, true);
    }

    @Test
    void osLocaisBaseVemDoScriptEORestauranteEPiscinaExigemServico() {
        assertEquals(8, passagemDAO.listarLocais().size());
        assertTrue(passagemDAO.procurarLocal(LocalHotel.RESTAURANTE).orElseThrow().isExigeServico());
        assertTrue(passagemDAO.procurarLocal(LocalHotel.PISCINA).orElseThrow().isExigeServico());
        assertFalse(passagemDAO.procurarLocal(LocalHotel.BAR).orElseThrow().isExigeServico());
    }

    @Test
    void inserirGuardaOLocalNovoComIdentificador() {
        LocalHotel guardado = passagemDAO.inserirLocal(padel());

        assertTrue(guardado.getId() > 0);
        LocalHotel lido = passagemDAO.procurarLocal("CAMPO_DE_PADEL").orElseThrow();
        assertEquals("Campo de padel", lido.getNome());
        assertEquals(1, lido.getPiso());
        assertTrue(lido.isExigeServico());
        assertEquals(9, passagemDAO.listarLocais().size());
    }

    @Test
    void inserirDoisLocaisComOMesmoCodigoEhRecusado() {
        passagemDAO.inserirLocal(padel());

        assertThrows(DAOException.class, () -> passagemDAO.inserirLocal(padel()));
    }

    @Test
    void atualizarMudaONomeOPisoEAExigenciaSemMudarOCodigo() {
        LocalHotel guardado = passagemDAO.inserirLocal(padel());

        passagemDAO.atualizarLocal(new LocalHotel(guardado.getId(), "CAMPO_DE_PADEL", "Padel 1", 0, false));

        LocalHotel lido = passagemDAO.procurarLocal("CAMPO_DE_PADEL").orElseThrow();
        assertEquals(guardado.getId(), lido.getId());
        assertEquals("Padel 1", lido.getNome());
        assertEquals(0, lido.getPiso());
        assertFalse(lido.isExigeServico());
    }

    @Test
    void atualizarUmLocalQueNaoExisteEhRecusado() {
        assertThrows(DAOException.class, () -> passagemDAO.atualizarLocal(padel()));
    }

    @Test
    void removeUmLocalSemUso() {
        passagemDAO.inserirLocal(padel());

        passagemDAO.removerLocal("CAMPO_DE_PADEL");

        assertTrue(passagemDAO.procurarLocal("CAMPO_DE_PADEL").isEmpty());
        assertThrows(DAOException.class, () -> passagemDAO.removerLocal("CAMPO_DE_PADEL"));
    }

    @Test
    void localComPassagensNaoSePodeRemover() {
        passagemDAO.inserirLocal(padel());
        CartaoMagnetico cartao = cartaoDAO.inserir(new CartaoMagnetico(1001, false));
        passagemDAO.inserir(new Passagem(0, cartao.getId(), cartao.getNumero(), null, "CAMPO_DE_PADEL",
                LocalDateTime.of(2026, 12, 1, 10, 0, 0)));

        assertThrows(DAOException.class, () -> passagemDAO.removerLocal("CAMPO_DE_PADEL"));
        assertEquals(1, passagemDAO.listarPorLocal("CAMPO_DE_PADEL").size());
    }

    @Test
    void localComServicosLigadosNaoSePodeRemover() {
        LocalHotel guardado = passagemDAO.inserirLocal(padel());
        Servico aluguer = new Servico(0, TipoServico.SERVICO, "Aluguer do campo", "Desporto", "",
                new BigDecimal("20.00"), TipoCobranca.POR_UNIDADE, true);
        aluguer.ligarLocal(guardado);
        servicoDAO.inserir(aluguer);

        assertThrows(DAOException.class, () -> passagemDAO.removerLocal("CAMPO_DE_PADEL"));
    }
}
