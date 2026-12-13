package com.hotel4you.hotel4you.DAO;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.DriverManager;
import java.sql.DriverPropertyInfo;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Logger;

/**
 * Driver JDBC só para os testes (S9-01, S9-02): conta as ligações abertas e as consultas feitas pelos DAO,
 * sem mexer no código da aplicação. O {@link BaseDadosH2} põe o {@code DBConnection} a usar o URL
 * {@code jdbc:contar:<url do H2>}; este driver abre a ligação ao H2 e conta cada {@code prepareStatement},
 * {@code createStatement} e {@code prepareCall}.
 * <p>
 * Serve para provar que uma lista não faz "uma consulta por linha": o número de consultas tem de ser o
 * mesmo, sejam quantas forem as linhas.
 */
public final class ContadorJdbc implements Driver {

    static final String PREFIXO = "jdbc:contar:";

    private static final Set<String> CONSULTAS = Set.of("prepareStatement", "createStatement", "prepareCall");
    private static final AtomicInteger LIGACOES = new AtomicInteger();
    private static final AtomicInteger FEITAS = new AtomicInteger();
    private static boolean registado;

    /** Regista o driver (uma vez). */
    static synchronized void registar() {
        if (!registado) {
            try {
                DriverManager.registerDriver(new ContadorJdbc());
            } catch (SQLException e) {
                throw new IllegalStateException(e);
            }
            registado = true;
        }
    }

    /** @return ligações abertas pelos DAO desde o arranque dos testes */
    public static int ligacoes() {
        return LIGACOES.get();
    }

    /** @return consultas (statements) criadas pelos DAO desde o arranque dos testes */
    public static int consultas() {
        return FEITAS.get();
    }

    @Override
    public Connection connect(String url, Properties info) throws SQLException {
        if (!acceptsURL(url)) {
            return null;
        }
        Connection real = DriverManager.getConnection(url.substring(PREFIXO.length()), info);
        LIGACOES.incrementAndGet();
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[]{Connection.class}, (proxy, metodo, argumentos) -> {
                    if (CONSULTAS.contains(metodo.getName())) {
                        FEITAS.incrementAndGet();
                    }
                    try {
                        return metodo.invoke(real, argumentos);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }

    @Override
    public boolean acceptsURL(String url) {
        return url != null && url.startsWith(PREFIXO);
    }

    @Override
    public DriverPropertyInfo[] getPropertyInfo(String url, Properties info) {
        return new DriverPropertyInfo[0];
    }

    @Override
    public int getMajorVersion() {
        return 1;
    }

    @Override
    public int getMinorVersion() {
        return 0;
    }

    @Override
    public boolean jdbcCompliant() {
        return false;
    }

    @Override
    public Logger getParentLogger() throws SQLFeatureNotSupportedException {
        throw new SQLFeatureNotSupportedException();
    }
}
