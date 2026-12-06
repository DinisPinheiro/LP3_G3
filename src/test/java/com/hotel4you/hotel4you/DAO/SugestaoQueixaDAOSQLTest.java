package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.SugestaoQueixa;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.EstadoSugestao;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import com.hotel4you.hotel4you.Model.enums.TipoSugestao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** S8-02: as sugestões e queixas ficam guardadas na base de dados e os filtros são feitos no SQL. */
class SugestaoQueixaDAOSQLTest extends PersistenciaBase {

    private static final LocalDateTime ONTEM = LocalDateTime.of(2026, 12, 5, 9, 0);
    private static final LocalDateTime HOJE = LocalDateTime.of(2026, 12, 6, 9, 0);

    private final SugestaoQueixaDAO dao = new SugestaoQueixaDAOSQL();
    private Cliente maria;
    private Reserva reserva;
    private Utilizador rececionista;
    private Utilizador gestor;

    @BeforeEach
    void preparar() {
        maria = guardarCliente("Maria Silva", "PT1");
        Quarto quarto = guardarQuarto(201, TipoQuarto.DUPLO);
        LocalDate entrada = LocalDate.of(2026, 12, 1);
        reserva = reservaDAO.inserir(new Reserva(0, maria, quarto, entrada, entrada.plusDays(2)));
        rececionista = guardarUtilizador("rececao1", Perfil.RECECIONISTA);
        gestor = guardarUtilizador("gestor1", Perfil.GESTOR);
    }

    private SugestaoQueixa guardar(TipoSugestao tipo, Reserva daReserva, String texto, LocalDateTime quando) {
        return dao.inserir(SugestaoQueixa.registar(tipo, maria, daReserva, texto, rececionista, quando));
    }

    @Test
    void guardaEVoltaIgual() {
        SugestaoQueixa guardada = guardar(TipoSugestao.RECLAMACAO, reserva, "Ar condicionado avariado", HOJE);

        SugestaoQueixa lida = dao.procurarPorId(guardada.getId()).orElseThrow();
        assertTrue(lida.getId() > 0);
        assertEquals(TipoSugestao.RECLAMACAO, lida.getTipo());
        assertEquals("Ar condicionado avariado", lida.getDescricao());
        assertEquals(HOJE, lida.getDataHora());
        assertEquals(EstadoSugestao.ABERTA, lida.getEstado());
        assertEquals(maria.getId(), lida.getCliente().getId());
        assertEquals("Maria Silva", lida.getCliente().getNome());
        assertEquals(reserva.getId(), lida.getIdReserva());
        assertEquals("Nome de rececao1", lida.getRegistadaPor());
        assertNull(lida.getDataTratamento());
        assertNull(lida.getTratadaPor());
    }

    @Test
    void semReservaFicaSemReserva() {
        SugestaoQueixa guardada = guardar(TipoSugestao.SUGESTAO, null, "Mais toalhas", HOJE);

        assertNull(dao.procurarPorId(guardada.getId()).orElseThrow().getIdReserva());
    }

    @Test
    void filtraPorTipoEEstadoNoSqlDasMaisRecentesParaAsMaisAntigas() {
        SugestaoQueixa antiga = guardar(TipoSugestao.SUGESTAO, null, "Mais toalhas", ONTEM);
        SugestaoQueixa recente = guardar(TipoSugestao.RECLAMACAO, reserva, "Água fria", HOJE);
        recente.marcarComoTratada(gestor, HOJE.plusHours(1));
        dao.atualizarEstado(recente);

        assertEquals(List.of(recente.getId(), antiga.getId()), ids(dao.listar(null, null)));
        assertEquals(List.of(antiga.getId()), ids(dao.listar(TipoSugestao.SUGESTAO, null)));
        assertEquals(List.of(recente.getId()), ids(dao.listar(null, EstadoSugestao.RESOLVIDA)));
        assertEquals(List.of(recente.getId()), ids(dao.listar(TipoSugestao.RECLAMACAO, EstadoSugestao.RESOLVIDA)));
        assertTrue(dao.listar(TipoSugestao.SUGESTAO, EstadoSugestao.EM_ANALISE).isEmpty());
    }

    @Test
    void estadoTratadoFicaGuardadoComDataEQuem() {
        SugestaoQueixa queixa = guardar(TipoSugestao.RECLAMACAO, reserva, "Água fria", HOJE);
        queixa.colocarEmAnalise();
        dao.atualizarEstado(queixa);
        assertEquals(EstadoSugestao.EM_ANALISE, dao.procurarPorId(queixa.getId()).orElseThrow().getEstado());

        queixa.marcarComoTratada(gestor, HOJE.plusHours(3));
        dao.atualizarEstado(queixa);

        SugestaoQueixa lida = dao.procurarPorId(queixa.getId()).orElseThrow();
        assertEquals(EstadoSugestao.RESOLVIDA, lida.getEstado());
        assertEquals(HOJE.plusHours(3), lida.getDataTratamento());
        assertEquals(gestor.getId(), lida.getIdTratadaPor());
        assertEquals("Nome de gestor1", lida.getTratadaPor());
    }

    @Test
    void atualizarUmaQueNaoExisteDaErro() {
        SugestaoQueixa naoGuardada = SugestaoQueixa.registar(TipoSugestao.SUGESTAO, maria, null, "Mais toalhas",
                rececionista, HOJE);
        naoGuardada.setId(999);

        assertThrows(DAOException.class, () -> dao.atualizarEstado(naoGuardada));
    }

    private static List<Integer> ids(List<SugestaoQueixa> lista) {
        return lista.stream().map(SugestaoQueixa::getId).toList();
    }
}
