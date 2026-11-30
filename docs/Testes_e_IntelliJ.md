# Testes de persistência e IntelliJ (S7-04)

## Como funcionam
- Os testes de `src/test/java/.../DAO` (`*DAOSQLTest` e `CheckInCheckOutPersistenciaTest`) correm na **mesma base de dados
  da aplicação** (SQL Server do ISEP, lida de `db.properties`), como pediu o professor.
- **Nada fica gravado.** Cada teste abre uma ligação e uma transação, que **nunca é confirmada**: no fim faz-se
  *rollback* e os dados reais ficam exatamente como estavam (`BaseDadosSqlServer`). Dentro da transação o teste começa
  com as tabelas vazias e os dados de referência de `src/test/resources/db/esquema_teste.sql` (locais, acessos, vistas).
- Os DAO usados são os da aplicação; as transações deles (commit/rollback) funcionam normalmente dentro do teste.
- Cada entidade tem testes de **inserir, obter, atualizar, listar e eliminar** (comparando o objeto guardado com o lido),
  mais os erros (NIF repetido, chave estrangeira). `CheckInCheckOutPersistenciaTest` cobre o check-in e o check-out.
- Enquanto um teste corre, as tabelas ficam bloqueadas para os outros (milissegundos por teste): **não correr os testes
  ao mesmo tempo que alguém usa a aplicação**.
- Escolha da base de dados: `-Dh4y.bd=sqlserver` (sempre SQL Server), `-Dh4y.bd=h2` (H2 em memória, sem rede) ou, por
  omissão, **automático** (SQL Server se `db.properties` estiver preenchido e o servidor responder; senão H2, com aviso).
- O H2 usa o `esquema_teste.sql`; quando se acrescenta uma tabela/coluna nos scripts de `DATABASE/`, acrescentar também lá
  (o SQL Server real só precisa dos scripts, mas o `esquema_teste.sql` diz quais tabelas se esvaziam e que dados de
  referência se repõem).

## Correr
- Maven: `mvn clean test`. Só SQL Server: `mvn test -Dh4y.bd=sqlserver`. Primeira vez: experimentar um só teste, por exemplo
  `mvn test -Dh4y.bd=sqlserver -Dtest=ClienteDAOSQLTest`, e confirmar que os dados continuam iguais.
- IntelliJ: botão direito em `src/test/java` → *Run 'All Tests'*.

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
