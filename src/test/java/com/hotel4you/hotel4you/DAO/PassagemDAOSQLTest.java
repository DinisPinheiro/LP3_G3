package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Model.Passagem;
import com.hotel4you.hotel4you.DAO.db.DBConnection;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Persistência das passagens de cartão (S7-04): guardar uma picagem e consultá-la por cartão, por quarto e por
 * local, e ler os locais do hotel, no {@link PassagemDAOSQL}.
 */
class PassagemDAOSQLTest extends PersistenciaBase {

    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 11, 25, 12, 0, 0);
    private final PassagemDAO passagemDAO = new PassagemDAOSQL();
    private CartaoMagnetico cartao;
    private Quarto quarto;

    @BeforeEach
    void guardarCartaoEQuarto() {
        cartao = cartaoDAO.inserir(new CartaoMagnetico(1001, false));
        quarto = guardarQuarto(201, TipoQuarto.DUPLO);
    }

    private Passagem passagem(String local, Quarto doQuarto, LocalDateTime quando) {
        return new Passagem(0, cartao.getId(), cartao.getNumero(), doQuarto == null ? null : doQuarto.getId(),
                local, quando);
    }

    @Test
    void inserirGuardaAPassagemNumQuarto() {
        passagemDAO.inserir(passagem(LocalHotel.QUARTO, quarto, AGORA));

        List<Passagem> lidas = passagemDAO.listarPorCartao(1001);

        assertEquals(1, lidas.size());
        Passagem lida = lidas.get(0);
        assertTrue(lida.getId() > 0);
        assertEquals(cartao.getId(), lida.getIdCartao());
        assertEquals(1001, lida.getNumeroCartao());
        assertEquals(quarto.getId(), lida.getIdQuarto());
        assertEquals(201, lida.getNumeroQuarto());
        assertEquals(LocalHotel.QUARTO, lida.getLocal());
        assertEquals(AGORA, lida.getDataHora());
    }

    @Test
    void passagemForaDeUmQuartoFicaSemQuarto() {
        passagemDAO.inserir(passagem(LocalHotel.PISCINA, null, AGORA));

        Passagem lida = passagemDAO.listarPorLocal(LocalHotel.PISCINA).get(0);

        assertNull(lida.getIdQuarto());
        assertNull(lida.getNumeroQuarto());
    }

    @Test
    void consultaPorCartaoPorQuartoEPorLocalDevolveSoAsPassagensCertas() {
        CartaoMagnetico outroCartao = cartaoDAO.inserir(new CartaoMagnetico(1002, false));
        Quarto outroQuarto = guardarQuarto(202, TipoQuarto.DUPLO);
        passagemDAO.inserir(passagem(LocalHotel.QUARTO, quarto, AGORA));
        passagemDAO.inserir(passagem(LocalHotel.BAR, null, AGORA.plusMinutes(5)));
        passagemDAO.inserir(new Passagem(0, outroCartao.getId(), 1002, outroQuarto.getId(), LocalHotel.QUARTO,
                AGORA.plusMinutes(10)));

        assertEquals(2, passagemDAO.listarPorCartao(1001).size());
        assertEquals(1, passagemDAO.listarPorCartao(1002).size());
        assertEquals(1, passagemDAO.listarPorQuarto(201).size());
        assertEquals(1, passagemDAO.listarPorQuarto(202).size());
        assertEquals(2, passagemDAO.listarPorLocal(LocalHotel.QUARTO).size());
        assertEquals(1, passagemDAO.listarPorLocal(LocalHotel.BAR).size());
        assertTrue(passagemDAO.listarPorCartao(9999).isEmpty());
        assertTrue(passagemDAO.listarPorQuarto(399).isEmpty());
        assertTrue(passagemDAO.listarPorLocal(LocalHotel.COZINHA).isEmpty());
    }

    @Test
    void passagensVemDasMaisRecentesParaAsMaisAntigas() {
        passagemDAO.inserir(passagem(LocalHotel.BAR, null, AGORA));
        passagemDAO.inserir(passagem(LocalHotel.RECECAO, null, AGORA.plusHours(2)));
        passagemDAO.inserir(passagem(LocalHotel.PISCINA, null, AGORA.plusHours(1)));

        List<Passagem> lidas = passagemDAO.listarPorCartao(1001);

        assertEquals(List.of(LocalHotel.RECECAO, LocalHotel.PISCINA, LocalHotel.BAR),
                lidas.stream().map(Passagem::getLocal).toList());
    }

    @Test
    void locaisDoHotelVemDaBaseDeDados() {
        List<LocalHotel> locais = passagemDAO.listarLocais();

        assertEquals(8, locais.size());
        LocalHotel rececao = passagemDAO.procurarLocal(LocalHotel.RECECAO).orElseThrow();
        assertEquals("Receção", rececao.getNome());
        assertEquals(0, rececao.getPiso());
        assertTrue(passagemDAO.procurarLocal(LocalHotel.QUARTO).orElseThrow().isQuarto());
        assertTrue(passagemDAO.procurarLocal("INEXISTENTE").isEmpty());
    }

    @Test
    void passagemComCartaoOuLocalQueNaoExistemNaoEGuardada() {
        assertThrows(DAOException.class,
                () -> passagemDAO.inserir(new Passagem(0, 999, 9999, null, LocalHotel.BAR, AGORA)));
        assertThrows(DAOException.class, () -> passagemDAO.inserir(passagem("SOTAO", null, AGORA)));
        assertTrue(passagemDAO.listarPorCartao(1001).isEmpty());
    }

    @Test
    void acessosPorPerfilVemDaBaseDeDados() {
        Map<Perfil, Set<String>> acessos = passagemDAO.listarAcessosPorPerfil();

        assertEquals(5, acessos.size());
        assertEquals(8, acessos.get(Perfil.GESTOR).size());
        assertEquals(Set.of(LocalHotel.RECECAO), acessos.get(Perfil.RECECIONISTA));
        assertEquals(Set.of("BAR", "COZINHA", "RESTAURANTE"), acessos.get(Perfil.EMPRESA_RESTAURACAO));
        assertEquals(Set.of("QUARTO", "RESTAURANTE", "COZINHA"), acessos.get(Perfil.FUNCIONARIO));
        assertEquals(Set.of("ARMAZEM"), acessos.get(Perfil.FORNECEDOR));
    }

    @Test
    void alterarAsLinhasDeAcessoMudaOQueOPerfilPodePicar() throws SQLException {
        try (Connection conn = DBConnection.getConnection(); Statement st = conn.createStatement()) {
            st.executeUpdate("DELETE FROM dbo.AcessoPerfil WHERE Perfil = 'RECECIONISTA'");
            st.executeUpdate("INSERT INTO dbo.AcessoPerfil (Perfil, CodigoLocal) VALUES ('RECECIONISTA', 'BAR')");
        }

        Map<Perfil, Set<String>> acessos = passagemDAO.listarAcessosPorPerfil();

        assertEquals(Set.of("BAR"), acessos.get(Perfil.RECECIONISTA));
    }
}
