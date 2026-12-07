# Testes de persistência e IntelliJ (S7-04, S8-06)

## Como funcionam
- Os testes de `src/test/java/.../DAO` (`*DAOSQLTest`, `StockEncomendaDAOSQLTest` e `CheckInCheckOutPersistenciaTest`)
  correm numa **base de dados de teste isolada da de produção**: um H2 em memória, criado de raiz para cada teste pelo
  **script SQL** `src/test/resources/db/esquema_teste.sql` (mesmas tabelas, chaves e restrições dos scripts de `DATABASE/`,
  mais os dados de referência: locais do hotel, acessos por perfil e valores das vistas) e apagado no fim.
- **Não precisam de rede, de `db.properties` nem de credenciais**, por isso correm da mesma maneira (e passam) no Maven e no
  IntelliJ de todos os elementos, e nunca tocam nos dados reais do SQL Server do ISEP. Cada teste começa com a base vazia,
  por isso não dependem uns dos outros nem da ordem.
- Os DAO usados são os da aplicação (`ClienteDAOSQL`, `QuartoDAOSQL`, ...), com as suas transações (commit/rollback).
- Cada entidade tem testes de **inserir, obter, atualizar, listar e eliminar** (comparando o objeto guardado com o lido),
  mais os erros (NIF repetido, chave estrangeira, registo inexistente). Onde o DAO só tem parte destas operações, os testes
  cobrem as que existem: stock (entradas, saídas, histórico, consumível), encomendas e linhas, conversão de caixas, importações,
  passagens e acessos, XSD, configuração por tipo de quarto e suplementos das vistas. `CheckInCheckOutPersistenciaTest` cobre o
  check-in e o check-out.
- Os testes unitários que já existiam (model, controllers com DAO em memória, utils) mantêm-se como estavam.
- Quando se acrescenta uma tabela/coluna nos scripts de `DATABASE/`, acrescentar também em `esquema_teste.sql` (está em SQL do
  H2, modo SQL Server), senão os testes não a veem.

## Correr
- Maven: `mvn clean test` (todos) ou `mvn test -Dtest=ClienteDAOSQLTest` (um só).
- IntelliJ: botão direito em `src/test/java` → *Run 'All Tests'*.
- **Opcional, só para confirmar que o H2 se comporta como o servidor:** `mvn test -Dh4y.bd=sqlserver` corre os mesmos
  testes no SQL Server de `db.properties`, dentro de uma transação que **nunca é gravada** (rollback no fim). Enquanto corre,
  as tabelas ficam bloqueadas para os outros: não usar ao mesmo tempo que alguém usa a aplicação. Não é o modo normal.

## Se o IntelliJ der erro de módulo ou de JDK
Causas conhecidas neste projeto e correção (por esta ordem):
1. **Ficheiros do IntelliJ no Git.** A pasta `.idea/` está no `.gitignore` mas alguns ficheiros (`misc.xml`, ...) foram
   versionados antes. O `misc.xml` pede um JDK com o nome `17`; num computador com outro JDK (21, 25, `temurin-17`...)
   aparece "JDK não definido" / módulo sem SDK. Uma vez, por alguém do grupo:
   `git rm -r --cached .idea` e commit. Os outros fazem `git pull`.
2. **Reimportar o projeto limpo.** Fechar o IntelliJ, apagar a pasta `.idea` e qualquer `*.iml` na pasta do projeto
   (não estão no Git), abrir o `pom.xml` com *File → Open → Open as Project*.
3. **Escolher um JDK 17 ou superior** em *File → Project Structure → Project → SDK* (e *Language level* 17) e em
   *Settings → Build Tools → Maven → Runner → JDK* (*Use Project JDK*). O `pom.xml` usa `release 17`, por isso
   qualquer JDK ≥ 17 compila.
4. *Maven → Reload All Maven Projects* (ícone de recarregar no separador Maven) e *Build → Rebuild Project*.
5. Só em último caso: *File → Invalidate Caches → Invalidate and Restart*.

Se o erro persistir, anotar a **mensagem exata** e a versão do IntelliJ/JDK desse computador.
