package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Artigo;
import com.hotel4you.hotel4you.Model.CartaoMagnetico;
import com.hotel4you.hotel4you.Model.Cliente;
import com.hotel4you.hotel4you.Model.FuncionarioComCartao;
import com.hotel4you.hotel4you.Model.ProdutoReserva;
import com.hotel4you.hotel4you.Model.Quarto;
import com.hotel4you.hotel4you.Model.Reserva;
import com.hotel4you.hotel4you.Model.Servico;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import com.hotel4you.hotel4you.Model.enums.TipoQuarto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * S9-01 Consultas SQL otimizadas. Cada teste compara o resultado <b>antes</b> da alteração (ler tudo e
 * filtrar no código, como os controllers faziam) com o resultado <b>depois</b> (o filtro no {@code WHERE}
 * e o {@code JOIN} na consulta): têm de ser iguais. Também se confirma que as listas não fazem uma
 * consulta por linha (com o {@link ContadorJdbc}, só no H2).
 */
class ConsultasOtimizadasTest extends PersistenciaBase {

    private static final String[] PESQUISAS = {"", "  ", "ana", "ANA", "Silva", "20", "201", "3", "nada", "50%", "_"};

    private Cliente ana;
    private Cliente bruno;
    private Cliente carla;
    private Quarto q201;
    private Quarto q202;
    private Quarto q301;

    @BeforeEach
    void preparar() {
        ana = guardarCliente("Ana Silva", "123456789");
        bruno = guardarCliente("Bruno Costa", "234567890");
        carla = guardarCliente("carla dias", "PT 345");
        q201 = guardarQuarto(201, TipoQuarto.DUPLO);
        q202 = guardarQuarto(202, TipoQuarto.INDIVIDUAL);
        q301 = guardarQuarto(301, TipoQuarto.FAMILIA);
    }

    // ---- Reservas -------------------------------------------------------------------------------------

    @Test
    void pesquisaDeReservasNoSqlDaOMesmoResultadoQueOFiltroNoCodigo() {
        guardarReservas(9);

        for (String texto : PESQUISAS) {
            assertEquals(ids(filtroAntigoDasReservas(reservaDAO.listarTodos(), texto)),
                    ids(reservaDAO.pesquisar(texto)), "pesquisa '" + texto + "'");
        }
        // Pelo número da reserva (só o número exato, como antes).
        Reserva primeira = reservaDAO.listarTodos().get(0);
        String numero = String.valueOf(primeira.getId());
        assertEquals(ids(filtroAntigoDasReservas(reservaDAO.listarTodos(), numero)),
                ids(reservaDAO.pesquisar(numero)));
    }

    @Test
    void reservaLidaComJoinTemOClienteOQuartoEOCartaoCertos() throws SQLException {
        Reserva reserva = reservaDAO.inserir(new Reserva(0, carla, q301, dia(1), dia(3)));
        CartaoMagnetico cartao = cartaoDAO.inserir(new CartaoMagnetico(0, 1001, false, true));
        bd.executar("UPDATE dbo.Reserva SET Estado = 'CHECK_IN', IdCartao = " + cartao.getId()
                + " WHERE IdReserva = " + reserva.getId());

        Reserva lida = reservaDAO.procurarPorId(reserva.getId()).orElseThrow();

        assertEquals("carla dias", lida.getCliente().getNome());
        assertEquals("PT 345", lida.getCliente().getDocumento());
        assertEquals(301, lida.getQuarto().getNumero());
        assertEquals(TipoQuarto.FAMILIA, lida.getQuarto().getTipo());
        assertEquals(1001, lida.getCartao().getNumero());
        assertTrue(lida.getCartao().isAtivo());
        // O quarto está ativo e o cartão também: as colunas com o mesmo nome não se misturam.
        assertTrue(lida.getQuarto().isAtivo());
    }

    @Test
    void mesmoQuartoEmVariasReservasEOMesmoObjetoComOsMesmosProdutos() throws SQLException {
        Artigo champo = guardarArtigo("Champô", 50);
        Reserva primeira = reservaDAO.inserir(new Reserva(0, ana, q201, dia(1), dia(2),
                List.of(), List.of(new ProdutoReserva(champo, 2))));
        Reserva segunda = reservaDAO.inserir(new Reserva(0, bruno, q201, dia(5), dia(6)));

        List<Reserva> lidas = reservaDAO.listarTodos();
        Reserva p = lidas.stream().filter(r -> r.getId() == primeira.getId()).findFirst().orElseThrow();
        Reserva s = lidas.stream().filter(r -> r.getId() == segunda.getId()).findFirst().orElseThrow();

        assertTrue(p.getQuarto() == s.getQuarto(), "o quarto 201 deve ser lido uma só vez");
        assertEquals(1, p.getProdutos().size());
        assertEquals(0, s.getProdutos().size());
    }

    @Test
    void listaDeReservasFazSempreAsMesmasConsultas() {
        assumeTrue(bd instanceof BaseDadosH2, "a contagem de consultas só existe no H2");
        guardarReservas(2);
        int antes = ContadorJdbc.consultas();
        assertEquals(2, reservaDAO.listarTodos().size());
        int paraDuas = ContadorJdbc.consultas() - antes;

        guardarReservas(10);
        antes = ContadorJdbc.consultas();
        assertEquals(12, reservaDAO.listarTodos().size());
        int paraDoze = ContadorJdbc.consultas() - antes;

        // 1 consulta com JOIN (reserva + cliente + quarto + cartão) e 4 para serviços, produtos e
        // equipamentos/produtos dos quartos, sejam quantas forem as reservas.
        assertEquals(paraDuas, paraDoze);
        assertEquals(5, paraDoze);
    }

    // ---- Utilizadores ---------------------------------------------------------------------------------

    @Test
    void loginSoEncontraUtilizadoresAtivosComOFiltroNoSql() {
        Utilizador ativo = guardarUtilizador("rececao1", Perfil.RECECIONISTA);
        Utilizador inativo = guardarUtilizador("rececao2", Perfil.RECECIONISTA);
        inativo.setAtivo(false);
        utilizadorDAO.atualizar(inativo);

        for (String username : new String[]{"rececao1", "RECECAO1", " rececao1 ", "rececao2", "ninguem"}) {
            Optional<Utilizador> antes = utilizadorDAO.procurarPorUsername(username.trim()).filter(Utilizador::isAtivo);
            Optional<Utilizador> depois = utilizadorDAO.procurarAtivoPorUsername(username);
            assertEquals(antes.map(Utilizador::getId), depois.map(Utilizador::getId), username);
        }
        assertEquals(ativo.getId(), utilizadorDAO.procurarAtivoPorUsername("rececao1").orElseThrow().getId());
    }

    @Test
    void utilizadoresComCartoesNumaSoConsultaDaOMesmoQueJuntarNoCodigo() {
        Utilizador gestor = guardarUtilizador("gestor1", Perfil.GESTOR);
        Utilizador rececao = guardarUtilizador("rececao1", Perfil.RECECIONISTA);
        Utilizador fornecedor = guardarUtilizador("forn1", Perfil.FORNECEDOR);
        cartaoDAO.inserir(new CartaoMagnetico(0, 1, true, true));
        cartaoDAO.inserir(new CartaoMagnetico(0, 2, true, true));
        cartaoDAO.inserir(CartaoMagnetico.paraFuncionario(201, rececao.getId()));
        cartaoDAO.inserir(new CartaoMagnetico(0, 1001, false, true));

        int antes = ContadorJdbc.consultas();
        List<FuncionarioComCartao> depois = utilizadorDAO.listarComCartoes();
        int consultas = ContadorJdbc.consultas() - antes;
        List<FuncionarioComCartao> antigo = juntarNoCodigo();

        assertEquals(antigo.size(), depois.size());
        for (int i = 0; i < antigo.size(); i++) {
            assertEquals(antigo.get(i).funcionario().getId(), depois.get(i).funcionario().getId());
            assertEquals(numero(antigo.get(i).cartao()), numero(depois.get(i).cartao()));
            assertEquals(numero(antigo.get(i).segundoCartao()), numero(depois.get(i).segundoCartao()));
        }
        FuncionarioComCartao doGestor = depois.stream()
                .filter(f -> f.funcionario().getId() == gestor.getId()).findFirst().orElseThrow();
        assertEquals(1, doGestor.cartao().getNumero());
        assertEquals(2, doGestor.segundoCartao().getNumero());
        assertNull(depois.stream().filter(f -> f.funcionario().getId() == fornecedor.getId())
                .findFirst().orElseThrow().cartao());
        if (bd instanceof BaseDadosH2) {
            assertEquals(1, consultas, "antes eram 4 consultas (cartões, mestre 1, mestre 2, utilizadores)");
        }
    }

    // ---- Produtos -------------------------------------------------------------------------------------

    @Test
    void produtosDisponiveisNoSqlDaoOMesmoQueOFiltroNoCodigo() throws SQLException {
        Artigo champo = guardarArtigo("Champô", 2);
        guardarArtigo("Gel de banho", 0);
        guardarArtigo("Toalha", 10);
        // A reserva com check-in usa os 2 champôs: deixa de haver champô disponível.
        Reserva reserva = reservaDAO.inserir(new Reserva(0, ana, q202, dia(1), dia(2),
                List.of(), List.of(new ProdutoReserva(champo, 2))));
        CartaoMagnetico cartao = cartaoDAO.inserir(new CartaoMagnetico(0, 1001, false, true));
        bd.executar("UPDATE dbo.Reserva SET Estado = 'CHECK_IN', IdCartao = " + cartao.getId()
                + " WHERE IdReserva = " + reserva.getId());

        List<Artigo> antes = stockDAO.listarArtigos().stream().filter(a -> a.getQuantidadeDisponivel() > 0).toList();
        List<Artigo> depois = stockDAO.listarArtigosDisponiveis();

        assertEquals(nomes(antes), nomes(depois));
        assertEquals(List.of("Toalha"), nomes(depois));
    }

    @Test
    void procurarArtigoPorIdDaOMesmoQueProcurarNaLista() throws SQLException {
        Artigo toalha = guardarArtigo("Toalha", 10);

        Artigo antes = stockDAO.listarArtigos().stream().filter(a -> a.getId() == toalha.getId()).findFirst().orElseThrow();
        Artigo depois = stockDAO.procurarArtigo(toalha.getId()).orElseThrow();

        assertEquals(antes.getNome(), depois.getNome());
        assertEquals(antes.getQuantidadeAtual(), depois.getQuantidadeAtual());
        assertEquals(antes.getQuantidadeDisponivel(), depois.getQuantidadeDisponivel());
        assertFalse(stockDAO.procurarArtigo(9999).isPresent());
    }

    // ---- Clientes e serviços --------------------------------------------------------------------------

    @Test
    void pesquisaDeClientesNoSqlDaOMesmoQueOFiltroNoCodigo() {
        for (String texto : new String[]{"", "ana", "SILVA", "DIAS", "1234", "pt345", "PT 3", "x", "%"}) {
            assertEquals(nomesClientes(filtroAntigoDosClientes(clienteDAO.listarTodos(), texto)),
                    nomesClientes(clienteDAO.pesquisar(texto)), "pesquisa '" + texto + "'");
        }
    }

    @Test
    void servicosDeUmLocalNoSqlDaoOMesmoQueOFiltroNoCodigo() throws SQLException {
        // Um extra de quarto nunca tem local (regra do model), mesmo que a coluna esteja preenchida.
        bd.executar("INSERT INTO dbo.Servico (Nome, Tipo, Valor, IdLocal) VALUES "
                + "('Massagem', 'SERVICO', 30, (SELECT IdLocal FROM dbo.LocalHotel WHERE Codigo = 'PISCINA')), "
                + "('Jantar', 'SERVICO', 25, (SELECT IdLocal FROM dbo.LocalHotel WHERE Codigo = 'RESTAURANTE')), "
                + "('Toalha extra', 'EXTRA', 2, (SELECT IdLocal FROM dbo.LocalHotel WHERE Codigo = 'PISCINA'))");

        assertEquals(List.of("Massagem"), servicoDAO.listarPorLocal("PISCINA").stream().map(Servico::getNome).toList());
        for (String codigo : new String[]{"PISCINA", "RESTAURANTE", "BAR", "QUARTO"}) {
            List<Servico> antes = servicoDAO.listarTodos().stream()
                    .filter(s -> s.temLocal() && s.getLocal().getCodigo().equals(codigo)).toList();
            assertEquals(antes.stream().map(Servico::getNome).toList(),
                    servicoDAO.listarPorLocal(codigo).stream().map(Servico::getNome).toList(), codigo);
        }
    }

    // ---- O que os controllers faziam antes (filtro no código) ----------------------------------------

    private static List<Reserva> filtroAntigoDasReservas(List<Reserva> reservas, String pesquisa) {
        if (pesquisa == null || pesquisa.isBlank()) {
            return reservas;
        }
        String texto = pesquisa.trim().toLowerCase(Locale.ROOT);
        return reservas.stream()
                .filter(r -> r.getCliente().getNome().toLowerCase(Locale.ROOT).contains(texto)
                        || String.valueOf(r.getQuarto().getNumero()).contains(texto)
                        || String.valueOf(r.getId()).equals(texto))
                .toList();
    }

    private static List<Cliente> filtroAntigoDosClientes(List<Cliente> clientes, String pesquisa) {
        List<Cliente> lista = clientes;
        if (pesquisa != null && !pesquisa.isBlank()) {
            String nome = pesquisa.trim().toLowerCase(Locale.ROOT);
            String documento = pesquisa.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
            lista = clientes.stream()
                    .filter(c -> c.getNome().toLowerCase(Locale.ROOT).contains(nome)
                            || c.getDocumento().toLowerCase(Locale.ROOT).contains(documento))
                    .toList();
        }
        return lista.stream().sorted(Comparator.comparing(Cliente::getNome, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    /** Como o GestaoFuncionariosController juntava antes os utilizadores e os cartões (4 consultas). */
    private List<FuncionarioComCartao> juntarNoCodigo() {
        Map<Integer, CartaoMagnetico> porDono = new HashMap<>();
        for (CartaoMagnetico cartao : cartaoDAO.listarTodos()) {
            if (cartao.getIdUtilizador() != null) {
                porDono.put(cartao.getIdUtilizador(), cartao);
            }
        }
        CartaoMagnetico mestre1 = cartaoDAO.procurarPorNumero(1).orElse(null);
        CartaoMagnetico mestre2 = cartaoDAO.procurarPorNumero(2).orElse(null);
        return utilizadorDAO.listarTodos().stream()
                .map(u -> u.getPerfil() == Perfil.GESTOR
                        ? new FuncionarioComCartao(u, mestre1, mestre2)
                        : new FuncionarioComCartao(u, porDono.get(u.getId())))
                .toList();
    }

    // ---- auxiliares ------------------------------------------------------------------------------------

    /** Guarda reservas sem sobreposições, alternando os clientes e os quartos. */
    private void guardarReservas(int quantas) {
        Cliente[] clientes = {ana, bruno, carla};
        Quarto[] quartos = {q201, q202, q301};
        int existentes = reservaDAO.listarTodos().size();
        for (int i = existentes; i < existentes + quantas; i++) {
            reservaDAO.inserir(new Reserva(0, clientes[i % 3], quartos[i % 3], dia(i * 3 + 1), dia(i * 3 + 2)));
        }
    }

    private static LocalDate dia(int n) {
        return LocalDate.of(2027, 1, 1).plusDays(n);
    }

    private static List<Integer> ids(List<Reserva> reservas) {
        return reservas.stream().map(Reserva::getId).toList();
    }

    private static List<String> nomes(List<Artigo> artigos) {
        return artigos.stream().map(Artigo::getNome).toList();
    }

    private static List<String> nomesClientes(List<Cliente> clientes) {
        return clientes.stream().map(Cliente::getNome).toList();
    }

    private static Integer numero(CartaoMagnetico cartao) {
        return cartao == null ? null : cartao.getNumero();
    }
}
