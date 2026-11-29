# Testes de persistência e IntelliJ (S7-04)

## Como funcionam
- Cada teste de `src/test/java/.../DAO/*DAOSQLTest` cria uma base de dados **H2 nova, em memória**, a partir de
  `src/test/resources/db/esquema_teste.sql`, e apaga-a no fim (`PersistenciaBase` + `BaseDadosH2.comEsquema`).
- Nunca se liga ao SQL Server do ISEP; não precisa de rede nem de `db.properties`.
- Cada entidade tem testes de **inserir, obter, atualizar, listar e eliminar**, a comparar o objeto guardado com o
  lido (`assertMesmo...`), mais os erros (NIF repetido, chave estrangeira, valores inválidos).
- `CheckInCheckOutPersistenciaTest` cobre o check-in e o check-out (estado, cartão, datas, quarto libertado, stock).
- Quando se acrescenta uma tabela/coluna num script de `DATABASE/`, acrescentar também em `esquema_teste.sql`.

## Correr
- Maven: `mvn clean test` (ou `./mvnw clean test` no Windows: `mvnw.cmd clean test`).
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
