/* =====================================================================
   Hotel4You - S6-06 Picagem de cartão completa

   O que faz:
     1. Cria a tabela dbo.LocalHotel (locais onde se pica o cartão) e os 8 locais do hotel.
     1b. Cria a tabela dbo.AcessoPerfil (que locais cada profissão pode picar) com os valores iniciais.
     2. Liga dbo.Passagem a dbo.LocalHotel (o local passa a ser uma chave estrangeira em vez de
        uma lista fixa de 4 valores) e cria o índice para consultar passagens por local.
     3. Acrescenta a dbo.CartaoMagnetico a coluna IdUtilizador (dono do cartão de funcionário)
        e o perfil FUNCIONARIO a dbo.Utilizador.
     4. Os cartões dos gestores são só o 1 e o 2: o 1.º gestor fica com o cartão 1 e o 2.º com o 2.
        Não há outros números para gestores. Os outros funcionários (rececionista, restauração,
        funcionário) recebem um cartão próprio, com números a partir de 201.

   Precisa de EsquemaDB_2_1.sql, EsquemaDB_2_2_checkin.sql e EsquemaDB_S6_passagens.sql.
   Pode ser executado mais do que uma vez (também por cima das versões anteriores deste script): só
   cria ou corrige o que ainda não está certo. Depois de criar funcionários diretamente na base de
   dados, volte a executá-lo para lhes emitir o cartão.
   ===================================================================== */
SET NOCOUNT ON;
SET QUOTED_IDENTIFIER ON;   -- necessário para o índice filtrado UX_Cartao_Utilizador
SET ANSI_NULLS ON;
GO

USE [2026_LP3_FEIRA_G3];
GO

SELECT DB_NAME() AS BaseDeDadosAtual;   -- tem de ser 2026_LP3_FEIRA_G3 (a que a aplicação usa)
GO


/* ---------------------------------------------------------------------
   0. Confirma que as tabelas de que depende já existem
   --------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.Passagem', N'U') IS NULL
    OR OBJECT_ID(N'dbo.CartaoMagnetico', N'U') IS NULL
    OR OBJECT_ID(N'dbo.Utilizador', N'U') IS NULL
    RAISERROR(N'Faltam tabelas. Execute primeiro EsquemaDB_2_1.sql, EsquemaDB_2_2_checkin.sql e EsquemaDB_S6_passagens.sql.', 16, 1);
GO


/* ---------------------------------------------------------------------
   1. Locais do hotel
      Piso NULL só no QUARTO (o piso depende do quarto: 2 ou 3).
      Codigo é NVARCHAR(30), igual a dbo.Passagem.Local, para poder ser chave estrangeira.
   --------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.LocalHotel', N'U') IS NULL
BEGIN
CREATE TABLE dbo.LocalHotel (
                                IdLocal INT IDENTITY(1,1) NOT NULL,
                                Codigo  NVARCHAR(30)      NOT NULL,
                                Nome    NVARCHAR(60)      NOT NULL,
                                Piso    SMALLINT          NULL,

                                CONSTRAINT PK_LocalHotel        PRIMARY KEY (IdLocal),
                                CONSTRAINT UQ_LocalHotel_Codigo UNIQUE (Codigo),
                                CONSTRAINT CK_LocalHotel_Piso   CHECK (Piso BETWEEN -1 AND 3),
                                CONSTRAINT CK_LocalHotel_Quarto CHECK ((Codigo = N'QUARTO' AND Piso IS NULL)
                                    OR (Codigo <> N'QUARTO' AND Piso IS NOT NULL))
);
END;
GO

IF OBJECT_ID(N'dbo.LocalHotel', N'U') IS NOT NULL
BEGIN
INSERT INTO dbo.LocalHotel (Codigo, Nome, Piso)
SELECT v.Codigo, v.Nome, v.Piso
FROM (VALUES
          (N'QUARTO',       N'Quarto',               CAST(NULL AS SMALLINT)),
          (N'RESTAURANTE',  N'Restaurante',          CAST(1 AS SMALLINT)),
          (N'PISCINA',      N'Piscina',              CAST(1 AS SMALLINT)),
          (N'COZINHA',      N'Cozinha',              CAST(1 AS SMALLINT)),
          (N'RECECAO',      N'Receção',              CAST(0 AS SMALLINT)),
          (N'BAR',          N'Bar',                  CAST(0 AS SMALLINT)),
          (N'CONFERENCIAS', N'Sala de conferências', CAST(0 AS SMALLINT)),
          (N'ARMAZEM',      N'Armazém',              CAST(-1 AS SMALLINT))
     ) AS v (Codigo, Nome, Piso)
WHERE NOT EXISTS (SELECT 1 FROM dbo.LocalHotel l WHERE l.Codigo = v.Codigo);
END;
GO


/* ---------------------------------------------------------------------
   1b. Acessos por perfil: que locais cada profissão pode picar com o cartão de funcionário.
       A aplicação lê esta tabela (PassagemDAO). Para mudar as permissões basta alterar as linhas,
       sem mexer no código. O gestor tem sempre todos os locais.
       Só se preenche quando a tabela é criada, para não desfazer alterações feitas à mão.
   --------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.AcessoPerfil', N'U') IS NULL AND OBJECT_ID(N'dbo.LocalHotel', N'U') IS NOT NULL
BEGIN
CREATE TABLE dbo.AcessoPerfil (
                                  Perfil      VARCHAR(30)  NOT NULL,
                                  CodigoLocal NVARCHAR(30) NOT NULL,

                                  CONSTRAINT PK_AcessoPerfil PRIMARY KEY (Perfil, CodigoLocal),
                                  CONSTRAINT FK_AcessoPerfil_LocalHotel FOREIGN KEY (CodigoLocal) REFERENCES dbo.LocalHotel (Codigo)
);
END;
GO

IF OBJECT_ID(N'dbo.AcessoPerfil', N'U') IS NOT NULL
    AND NOT EXISTS (SELECT 1 FROM dbo.AcessoPerfil)
BEGIN
INSERT INTO dbo.AcessoPerfil (Perfil, CodigoLocal)
VALUES
    ('GESTOR',              N'QUARTO'),
    ('GESTOR',              N'RESTAURANTE'),
    ('GESTOR',              N'PISCINA'),
    ('GESTOR',              N'COZINHA'),
    ('GESTOR',              N'RECECAO'),
    ('GESTOR',              N'BAR'),
    ('GESTOR',              N'CONFERENCIAS'),
    ('GESTOR',              N'ARMAZEM'),
    ('RECECIONISTA',        N'RECECAO'),
    ('EMPRESA_RESTAURACAO', N'BAR'),
    ('EMPRESA_RESTAURACAO', N'COZINHA'),
    ('EMPRESA_RESTAURACAO', N'RESTAURANTE'),
    ('FUNCIONARIO',         N'QUARTO'),
    ('FUNCIONARIO',         N'RESTAURANTE'),
    ('FUNCIONARIO',         N'COZINHA'),
    ('FORNECEDOR',          N'ARMAZEM');
END;
GO


/* ---------------------------------------------------------------------
   2. dbo.Passagem passa a referenciar dbo.LocalHotel
   --------------------------------------------------------------------- */
IF EXISTS (SELECT 1 FROM sys.check_constraints
           WHERE name = N'CK_Passagem_Local' AND parent_object_id = OBJECT_ID(N'dbo.Passagem'))
ALTER TABLE dbo.Passagem DROP CONSTRAINT CK_Passagem_Local;
GO

IF OBJECT_ID(N'dbo.Passagem', N'U') IS NOT NULL
    AND OBJECT_ID(N'dbo.LocalHotel', N'U') IS NOT NULL
    AND NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name = N'FK_Passagem_LocalHotel')
ALTER TABLE dbo.Passagem
    ADD CONSTRAINT FK_Passagem_LocalHotel FOREIGN KEY (Local) REFERENCES dbo.LocalHotel (Codigo);
GO

IF OBJECT_ID(N'dbo.Passagem', N'U') IS NOT NULL
    AND NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_Passagem_Local' AND object_id = OBJECT_ID(N'dbo.Passagem'))
CREATE INDEX IX_Passagem_Local ON dbo.Passagem (Local, DataHora);
GO


/* ---------------------------------------------------------------------
   3. Dono do cartão (NULL nos cartões de cliente) e perfil FUNCIONARIO
   --------------------------------------------------------------------- */
IF COL_LENGTH(N'dbo.CartaoMagnetico', N'IdUtilizador') IS NULL
ALTER TABLE dbo.CartaoMagnetico ADD IdUtilizador INT NULL;
GO

IF COL_LENGTH(N'dbo.CartaoMagnetico', N'IdUtilizador') IS NOT NULL
    AND NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name = N'FK_Cartao_Utilizador')
ALTER TABLE dbo.CartaoMagnetico
    ADD CONSTRAINT FK_Cartao_Utilizador FOREIGN KEY (IdUtilizador) REFERENCES dbo.Utilizador (IdUtilizador);
GO

/* Cada funcionário tem um só cartão (UNIQUE ignorando NULL). */
IF COL_LENGTH(N'dbo.CartaoMagnetico', N'IdUtilizador') IS NOT NULL
    AND NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'UX_Cartao_Utilizador' AND object_id = OBJECT_ID(N'dbo.CartaoMagnetico'))
CREATE UNIQUE INDEX UX_Cartao_Utilizador ON dbo.CartaoMagnetico (IdUtilizador) WHERE IdUtilizador IS NOT NULL;
GO

/* O cartão do gestor tem dono: remove a regra da primeira versão do script. */
IF EXISTS (SELECT 1 FROM sys.check_constraints
           WHERE name = N'CK_Cartao_Mestre_SemDono' AND parent_object_id = OBJECT_ID(N'dbo.CartaoMagnetico'))
ALTER TABLE dbo.CartaoMagnetico DROP CONSTRAINT CK_Cartao_Mestre_SemDono;
GO

/* Novo perfil FUNCIONARIO (quartos, restaurante e cozinha). */
IF EXISTS (SELECT 1 FROM sys.check_constraints
           WHERE name = N'CK_Utilizador_Perfil' AND parent_object_id = OBJECT_ID(N'dbo.Utilizador')
             AND definition NOT LIKE N'%FUNCIONARIO%')
BEGIN
ALTER TABLE dbo.Utilizador DROP CONSTRAINT CK_Utilizador_Perfil;
ALTER TABLE dbo.Utilizador ADD CONSTRAINT CK_Utilizador_Perfil
    CHECK (Perfil IN ('RECECIONISTA', 'GESTOR', 'EMPRESA_RESTAURACAO', 'FORNECEDOR', 'FUNCIONARIO'));
END;
GO


/* ---------------------------------------------------------------------
   4. Cartões dos gestores: só o 1 e o 2
      Cada gestor ativo que ainda não tem o cartão 1 ou 2 fica com o que estiver livre:
        - se esse cartão já existe sem dono (os cartões 1 e 2 do arranque), passa a ser dele;
        - se o gestor já tinha outro cartão (ex.: o 3 ou o 201 de versões anteriores), esse cartão
          passa a ter o número livre e as passagens ficam com ele;
        - senão cria-se o cartão.
      Um gestor a mais (com o 1 e o 2 já atribuídos) fica sem cartão.
   --------------------------------------------------------------------- */
DECLARE @idUtilizador INT, @numero INT, @idCartaoAtual INT, @idCartaoLivre INT;

DECLARE gestores CURSOR LOCAL FAST_FORWARD FOR
SELECT IdUtilizador FROM dbo.Utilizador WHERE Perfil = 'GESTOR' AND Ativo = 1 ORDER BY IdUtilizador;

OPEN gestores;
FETCH NEXT FROM gestores INTO @idUtilizador;

WHILE @@FETCH_STATUS = 0
BEGIN
    IF NOT EXISTS (SELECT 1 FROM dbo.CartaoMagnetico WHERE IdUtilizador = @idUtilizador AND Numero IN (1, 2))
BEGIN
        SET @numero = NULL;

        /* Menor número entre 1 e 2 que não é de outro funcionário nem de um cartão de cliente. */
SELECT TOP (1) @numero = n.N
FROM (VALUES (1), (2)) AS n (N)
WHERE NOT EXISTS (SELECT 1 FROM dbo.CartaoMagnetico c
                  WHERE c.Numero = n.N AND (c.IdUtilizador IS NOT NULL OR c.Mestre = 0))
ORDER BY n.N;

IF @numero IS NULL
BEGIN
            PRINT N'Aviso: o gestor ' + CAST(@idUtilizador AS NVARCHAR(20))
                + N' fica sem cartão (os cartões 1 e 2 já estão atribuídos).';
END
ELSE
BEGIN
            SET @idCartaoAtual = (SELECT TOP (1) IdCartao FROM dbo.CartaoMagnetico WHERE IdUtilizador = @idUtilizador);
            SET @idCartaoLivre = (SELECT TOP (1) IdCartao FROM dbo.CartaoMagnetico WHERE Numero = @numero);

            IF @idCartaoLivre IS NOT NULL
BEGIN
                /* Já existe um cartão sem dono com esse número: passa a ser deste gestor. */
                IF @idCartaoAtual IS NOT NULL
BEGIN
UPDATE dbo.Passagem SET IdCartao = @idCartaoLivre WHERE IdCartao = @idCartaoAtual;
DELETE FROM dbo.CartaoMagnetico WHERE IdCartao = @idCartaoAtual;
END;

UPDATE dbo.CartaoMagnetico
SET Mestre = 1, Ativo = 1, IdUtilizador = @idUtilizador
WHERE IdCartao = @idCartaoLivre;
END
ELSE IF @idCartaoAtual IS NOT NULL
BEGIN
                /* O gestor já tinha outro cartão: passa a ter o número livre (1 ou 2). */
UPDATE dbo.CartaoMagnetico SET Numero = @numero, Mestre = 1, Ativo = 1 WHERE IdCartao = @idCartaoAtual;
END
ELSE
BEGIN
INSERT INTO dbo.CartaoMagnetico (Numero, Mestre, Ativo, IdUtilizador)
VALUES (@numero, 1, 1, @idUtilizador);
END;
END;
END;

FETCH NEXT FROM gestores INTO @idUtilizador;
END;

CLOSE gestores;
DEALLOCATE gestores;
GO

/* Os gestores só têm o 1 e o 2: qualquer outro cartão de um gestor (ex.: 3, 4 ou 201) é apagado e,
   se tiver passagens registadas, fica desativado e sem dono para não perder o histórico. */
BEGIN TRY
    DELETE c
    FROM dbo.CartaoMagnetico c
    JOIN dbo.Utilizador u ON u.IdUtilizador = c.IdUtilizador
    WHERE u.Perfil = 'GESTOR' AND c.Numero NOT IN (1, 2)
      AND NOT EXISTS (SELECT 1 FROM dbo.Passagem p WHERE p.IdCartao = c.IdCartao);
END TRY
BEGIN CATCH
PRINT N'Aviso: alguns cartões de gestores não puderam ser apagados.';
END CATCH;
GO

UPDATE c
SET c.Ativo = 0, c.Mestre = 0, c.IdUtilizador = NULL
    FROM dbo.CartaoMagnetico c
JOIN dbo.Utilizador u ON u.IdUtilizador = c.IdUtilizador
WHERE u.Perfil = 'GESTOR' AND c.Numero NOT IN (1, 2);
GO

/* Um cartão sem dono e sem ser de cliente abriria tudo a quem soubesse o número: desativa-se e, se
   nunca foi usado, apaga-se. */
UPDATE dbo.CartaoMagnetico SET Ativo = 0 WHERE Mestre = 1 AND IdUtilizador IS NULL;
GO

BEGIN TRY
    DELETE c
    FROM dbo.CartaoMagnetico c
    WHERE c.Mestre = 1 AND c.IdUtilizador IS NULL
      AND NOT EXISTS (SELECT 1 FROM dbo.Passagem p WHERE p.IdCartao = c.IdCartao);
END TRY
BEGIN CATCH
PRINT N'Aviso: alguns cartões sem dono ficaram desativados (têm registos associados).';
END CATCH;
GO


/* ---------------------------------------------------------------------
   4b. Cartões dos outros funcionários (201, 202, ...); os dos clientes começam em 1001
   --------------------------------------------------------------------- */
DECLARE @ultimo INT = (SELECT COALESCE(MAX(Numero), 200) FROM dbo.CartaoMagnetico WHERE Numero BETWEEN 201 AND 999);

INSERT INTO dbo.CartaoMagnetico (Numero, Mestre, Ativo, IdUtilizador)
SELECT @ultimo + ROW_NUMBER() OVER (ORDER BY u.IdUtilizador), 0, 1, u.IdUtilizador
FROM dbo.Utilizador u
WHERE u.Ativo = 1
  AND u.Perfil IN ('RECECIONISTA', 'EMPRESA_RESTAURACAO', 'FUNCIONARIO')
  AND NOT EXISTS (SELECT 1 FROM dbo.CartaoMagnetico c WHERE c.IdUtilizador = u.IdUtilizador);
GO


/* ---------------------------------------------------------------------
   5. Verificação
   --------------------------------------------------------------------- */
SELECT IdLocal, Codigo, Nome, Piso FROM dbo.LocalHotel ORDER BY IdLocal;

SELECT Perfil, CodigoLocal AS LocalPermitido FROM dbo.AcessoPerfil ORDER BY Perfil, CodigoLocal;

SELECT c.Numero AS Cartao, u.Username, u.Perfil, c.Ativo
FROM dbo.CartaoMagnetico c
         JOIN dbo.Utilizador u ON u.IdUtilizador = c.IdUtilizador
ORDER BY c.Numero;
GO

PRINT N'Picagem de cartão completa: base de dados atualizada. Pode abrir a aplicação.';
GO
