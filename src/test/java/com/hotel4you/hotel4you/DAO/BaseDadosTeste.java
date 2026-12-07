package com.hotel4you.hotel4you.DAO;

import java.io.IOException;
import java.sql.SQLException;

/**
 * Base de dados onde correm os testes de persistência (S7-04, S8-06).
 * <p>
 * Os testes <b>nunca tocam na base de dados de produção</b>. Há duas implementações:
 * <ul>
 *   <li>{@link BaseDadosH2} (por omissão): base de dados <b>isolada</b>, em memória, criada de raiz para cada teste
 *       pelo script SQL {@code src/test/resources/db/esquema_teste.sql}. Não precisa de rede nem de credenciais,
 *       por isso corre da mesma maneira no Maven e no IntelliJ de todos os elementos do grupo;</li>
 *   <li>{@link BaseDadosSqlServer} (só se for pedido com {@code -Dh4y.bd=sqlserver}): corre os mesmos testes no
 *       SQL Server real, dentro de uma transação que nunca é gravada. Serve para confirmar que o H2 se comporta
 *       como o servidor; não é usado em condições normais.</li>
 * </ul>
 * Qual se usa decide-se em {@link #criar(String)}.
 */
public interface BaseDadosTeste {

    /** Propriedade do sistema que escolhe a base de dados: {@code h2} (por omissão) ou {@code sqlserver}. */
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
     *   <li>por omissão (ou {@code -Dh4y.bd=h2}): H2 em memória, criado pelo {@code esquema_teste.sql};</li>
     *   <li>{@code -Dh4y.bd=sqlserver}: usa o SQL Server de {@code db.properties} (falha se não houver ligação).</li>
     * </ul>
     *
     * @param nome nome do teste (só serve para dar nome à base H2)
     * @return a base de dados de teste, pronta a usar
     * @throws SQLException se não for possível prepará-la
     */
    static BaseDadosTeste criar(String nome) throws SQLException {
        String modo = System.getProperty(PROPRIEDADE_MODO, "h2").trim().toLowerCase();
        if (modo.equals("sqlserver")) {
            return BaseDadosSqlServer.abrir();
        }
        return BaseDadosH2.comEsquema(nome);
    }
}
