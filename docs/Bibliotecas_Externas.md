# Bibliotecas externas — Hotel4You (S7-07)

Todas as bibliotecas que não vêm no JDK, onde se usam e porquê. Versões em `pom.xml`.

| Biblioteca | Versão | Âmbito | Onde se usa | Justificação |
| --- | --- | --- | --- | --- |
| JavaFX (`javafx-controls`, `javafx-fxml`) | 21.0.6 | aplicação | `View/`, `Main`, FXML | Interface gráfica recomendada no enunciado; deixou de vir com o JDK. |
| Microsoft JDBC Driver (`mssql-jdbc`) | 12.8.1.jre11 | aplicação | `DAO/db/DBConnection` | Único driver oficial para o SQL Server do ISEP. Só a classe `DBConnection` abre ligações. |
| Jackson (`jackson-databind`) | 2.18.2 | aplicação | `Utils/LeitorEncomendaJson` | Leitura dos ficheiros JSON dos fornecedores (enunciado v1.1). Justificação e alternativas em [`Biblioteca_JSON.md`](Biblioteca_JSON.md). |
| JUnit Jupiter (`junit-jupiter-api` e `-engine`) | 5.12.1 | só testes | `src/test` | Testes unitários e de persistência exigidos pelo enunciado. |
| H2 Database (`h2`) | 2.3.232 | só testes | `src/test/.../BaseDadosH2` | Alternativa em memória para os testes de persistência quando não há ligação ao SQL Server (por omissão os testes usam a base de dados real, dentro de uma transação que é desfeita). Não vai na aplicação. |

Plugins Maven de apoio (não entram no executável): `maven-compiler-plugin`, `maven-surefire-plugin`,
`maven-javadoc-plugin` (Javadoc do código e dos testes) e `javafx-maven-plugin` (executar e gerar o executável).

## API de estacionamento (S10-07)

- **HTTP:** `java.net.http.HttpClient`, do próprio JDK (módulo `java.net.http`). Não acrescenta dependências e suporta tempos limite. Alternativas rejeitadas: OkHttp e Apache HttpClient (bibliotecas novas para só 6 pedidos).
- **JSON:** Jackson, já usado no projeto (S7-03). Evita ter duas bibliotecas para o mesmo, como aconteceria com o Gson.
