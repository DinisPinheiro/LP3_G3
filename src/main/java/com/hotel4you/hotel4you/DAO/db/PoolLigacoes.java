package com.hotel4you.hotel4you.DAO.db;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Pool simples de ligações à base de dados (S7-05).
 * <p>
 * Abrir uma ligação ao servidor do ISEP obriga a várias viagens pela rede (TCP, TLS e login). Em dados
 * móveis cada viagem pode demorar 100 ms ou mais, por isso abrir uma ligação nova em cada operação
 * tornava a aplicação lenta. Este pool guarda as ligações que os DAO fecham e volta a dá-las ao pedido
 * seguinte, que assim só faz a consulta.
 * <p>
 * Os DAO não mudam: continuam a usar try-with-resources. O {@code close()} da ligação que recebem não
 * fecha a ligação ao servidor; devolve-a ao pool. Antes de a devolver, fecha os statements que tenham
 * ficado abertos e desfaz uma transação que tenha ficado a meio.
 * <p>
 * Uma ligação parada há algum tempo é testada antes de ser reutilizada (a rede pode ter mudado, por
 * exemplo de Wi-Fi para dados móveis). Se não responder, é fechada e abre-se outra.
 */
final class PoolLigacoes {

    /** Abre uma ligação real ao servidor. */
    @FunctionalInterface
    interface Abertura {
        Connection abrir() throws SQLException;
    }

    private static final Logger LOG = Logger.getLogger(PoolLigacoes.class.getName());

    /** Uma ligação parada há mais do que isto é testada antes de ser usada. */
    static final long TESTAR_DEPOIS_DE_MS = 15_000;
    /** Uma ligação mais antiga do que isto é fechada e substituída (evita ligações "esquecidas" pela rede). */
    static final long VIDA_MAXIMA_MS = 10 * 60_000;
    private static final int TESTE_SEGUNDOS = 3;

    private final Abertura abertura;
    private final int maxInativas;
    private final int queryTimeoutSegundos;

    private final Deque<Inativa> inativas = new ArrayDeque<>();
    private int emUso;
    private boolean fechado;

    private final AtomicInteger abertasAoServidor = new AtomicInteger();
    private final AtomicInteger reutilizadas = new AtomicInteger();

    /** Diz, na thread que pediu, se a última ligação dada foi aberta agora (true) ou reutilizada. */
    private final ThreadLocal<Boolean> ultimaFoiNova = ThreadLocal.withInitial(() -> false);

    private record Inativa(Connection ligacao, long criadaEm, long devolvidaEm) {
    }

    /**
     * @param abertura             como abrir uma ligação real
     * @param maxInativas          quantas ligações paradas se guardam (as restantes são fechadas)
     * @param queryTimeoutSegundos tempo máximo de cada consulta (0 = sem limite)
     */
    PoolLigacoes(Abertura abertura, int maxInativas, int queryTimeoutSegundos) {
        this.abertura = abertura;
        this.maxInativas = maxInativas;
        this.queryTimeoutSegundos = queryTimeoutSegundos;
    }

    /**
     * Dá uma ligação: uma guardada (se ainda responder) ou uma nova.
     *
     * @return ligação pronta a usar; o {@code close()} devolve-a ao pool
     * @throws SQLException se for preciso abrir uma ligação nova e não for possível
     */
    Connection obter() throws SQLException {
        while (true) {
            Inativa guardada;
            synchronized (this) {
                guardada = inativas.pollFirst();
                if (guardada != null) {
                    emUso++;
                }
            }
            if (guardada == null) {
                break;
            }
            if (aindaServe(guardada)) {
                reutilizadas.incrementAndGet();
                ultimaFoiNova.set(false);
                return embrulhar(guardada.ligacao(), guardada.criadaEm());
            }
            synchronized (this) {
                emUso--;
            }
            fecharReal(guardada.ligacao());
        }

        Connection nova = abertura.abrir();
        abertasAoServidor.incrementAndGet();
        ultimaFoiNova.set(true);
        synchronized (this) {
            emUso++;
        }
        return embrulhar(nova, System.currentTimeMillis());
    }

    /** Fecha as ligações guardadas. As que estão em uso são fechadas quando forem devolvidas. */
    void fecharTodas() {
        List<Inativa> aFechar;
        synchronized (this) {
            fechado = true;
            aFechar = new ArrayList<>(inativas);
            inativas.clear();
        }
        aFechar.forEach(inativa -> fecharReal(inativa.ligacao()));
    }

    synchronized int emUso() {
        return emUso;
    }

    synchronized int inativas() {
        return inativas.size();
    }

    int abertasAoServidor() {
        return abertasAoServidor.get();
    }

    boolean ultimaFoiNova() {
        return ultimaFoiNova.get();
    }

    int reutilizadas() {
        return reutilizadas.get();
    }

    private boolean aindaServe(Inativa guardada) {
        long agora = System.currentTimeMillis();
        if (agora - guardada.criadaEm() > VIDA_MAXIMA_MS) {
            return false;
        }
        if (agora - guardada.devolvidaEm() < TESTAR_DEPOIS_DE_MS) {
            return true;
        }
        try {
            return guardada.ligacao().isValid(TESTE_SEGUNDOS);
        } catch (SQLException e) {
            return false;
        }
    }

    /** Recebe a ligação de volta (chamado pelo {@code close()} da ligação dada ao DAO). */
    private void devolver(Connection real, long criadaEm) {
        boolean serve = repor(real) && System.currentTimeMillis() - criadaEm <= VIDA_MAXIMA_MS;
        synchronized (this) {
            emUso--;
            if (serve && !fechado && inativas.size() < maxInativas) {
                // A última devolvida é a primeira a sair: é a que tem mais probabilidade de estar "acordada".
                inativas.addFirst(new Inativa(real, criadaEm, System.currentTimeMillis()));
                return;
            }
        }
        fecharReal(real);
    }

    /** Deixa a ligação como nova. Devolve {@code false} se não puder ser reutilizada. */
    private static boolean repor(Connection real) {
        try {
            if (real.isClosed()) {
                return false;
            }
            if (!real.getAutoCommit()) {
                real.rollback();
                real.setAutoCommit(true);
            }
            return true;
        } catch (SQLException e) {
            return false;
        }
    }

    private static void fecharReal(Connection real) {
        try {
            real.close();
        } catch (SQLException e) {
            LOG.log(Level.FINE, "Erro ao fechar uma ligação já sem uso", e);
        }
    }

    private Connection embrulhar(Connection real, long criadaEm) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class}, new LigacaoEmprestada(real, criadaEm));
    }

    /**
     * A ligação que o DAO recebe. Passa tudo à ligação real, exceto o {@code close()}, que a devolve ao
     * pool. Também põe o tempo máximo em cada statement criado.
     */
    private final class LigacaoEmprestada implements InvocationHandler {

        private final Connection real;
        private final long criadaEm;
        private final List<Statement> statements = new ArrayList<>();
        private boolean devolvida;

        private LigacaoEmprestada(Connection real, long criadaEm) {
            this.real = real;
            this.criadaEm = criadaEm;
        }

        @Override
        public Object invoke(Object proxy, Method metodo, Object[] args) throws Throwable {
            switch (metodo.getName()) {
                case "close" -> {
                    devolverAoPool();
                    return null;
                }
                case "isClosed" -> {
                    return devolvida || real.isClosed();
                }
                case "equals" -> {
                    return proxy == args[0];
                }
                case "hashCode" -> {
                    return System.identityHashCode(proxy);
                }
                case "toString" -> {
                    return "Ligação do pool (" + real + ")";
                }
                default -> {
                    // continua abaixo
                }
            }
            if (devolvida) {
                throw new SQLException("A ligação já foi fechada.", "08003");
            }
            Object resultado;
            try {
                resultado = metodo.invoke(real, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
            if (resultado instanceof Statement statement) {
                if (queryTimeoutSegundos > 0) {
                    statement.setQueryTimeout(queryTimeoutSegundos);
                }
                statements.add(statement);
                DBConnection.registarConsulta();
            }
            return resultado;
        }

        private void devolverAoPool() {
            if (devolvida) {
                return;
            }
            devolvida = true;
            for (Statement statement : statements) {
                try {
                    statement.close();
                } catch (SQLException e) {
                    LOG.log(Level.FINE, "Erro ao fechar um statement esquecido", e);
                }
            }
            statements.clear();
            devolver(real, criadaEm);
        }
    }
}
