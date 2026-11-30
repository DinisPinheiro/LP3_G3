package com.hotel4you.hotel4you.DAO;

import java.io.IOException;
import java.sql.SQLException;

/**
 * Base de dados onde correm os testes de persistência (S7-04).
 * <p>
 * Há duas implementações:
 * <ul>
 *   <li>{@link BaseDadosSqlServer}: a <b>mesma base de dados da aplicação</b> (a do SQL Server do ISEP, lida de
 *       {@code db.properties}). Cada teste corre numa transação que <b>nunca é gravada</b>: no fim volta tudo
 *       atrás e os dados reais ficam exatamente como estavam;</li>
 *   <li>{@link BaseDadosH2}: base de dados em memória, para quando não há ligação ao servidor.</li>
 * </ul>
 * Qual se usa decide-se em {@link #criar(String)}.
 */
public interface BaseDadosTeste {

    /** Propriedade do sistema que escolhe a base de dados: {@code sqlserver}, {@code h2} ou {@code auto}. */
    String PROPRIEDADE_MODO = "h4y.bd";

    /**
     * Executa instruções SQL na base de dados de teste (para preparar os dados de um teste).
     *
     * @param instrucoes instruções a executar, por ordem
     * @throws SQLException se alguma falhar
     */
    void executar(String... instrucoes) throws SQLException;

    /**
     * Termina o teste: desfaz tudo o que ele fez e repõe a configuração do {@code DBConnection}.
     *
     * @throws SQLException se não for possível desfazer
     * @throws IOException  se não for possível apagar o ficheiro de configuração temporário
     */
    void fechar() throws SQLException, IOException;

    /**
     * Abre a base de dados de teste.
     * <ul>
     *   <li>{@code -Dh4y.bd=sqlserver}: usa sempre o SQL Server (falha se não houver ligação);</li>
     *   <li>{@code -Dh4y.bd=h2}: usa sempre o H2 em memória;</li>
     *   <li>por omissão ({@code auto}): usa o SQL Server se {@code db.properties} estiver preenchido e o servidor
     *       responder; senão avisa e usa o H2.</li>
     * </ul>
     *
     * @param nome nome do teste (só serve para dar nome à base H2)
     * @return a base de dados de teste, pronta a usar
     * @throws SQLException se não for possível prepará-la
     */
    static BaseDadosTeste criar(String nome) throws SQLException {
        String modo = System.getProperty(PROPRIEDADE_MODO, "auto").trim().toLowerCase();
        switch (modo) {
            case "h2":
                return BaseDadosH2.comEsquema(nome);
            case "sqlserver":
                return BaseDadosSqlServer.abrir();
            default:
                if (BaseDadosSqlServer.servidorIndisponivel()) {
                    return BaseDadosH2.comEsquema(nome);   // já falhou neste arranque: não perde tempo a tentar outra vez
                }
                if (!BaseDadosSqlServer.configurada()) {
                    BaseDadosSqlServer.marcarIndisponivel("não há db.properties preenchido");
                    return BaseDadosH2.comEsquema(nome);
                }
                try {
                    return BaseDadosSqlServer.abrir();
                } catch (SQLException | RuntimeException e) {
                    BaseDadosSqlServer.marcarIndisponivel("não foi possível usar o SQL Server (" + e.getMessage() + ")");
                    return BaseDadosH2.comEsquema(nome);
                }
        }
    }
}
