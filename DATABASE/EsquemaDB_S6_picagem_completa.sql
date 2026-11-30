/* =====================================================================
   Hotel4You - S6-06 Picagem de cartão completa

   O que faz:
     1. Cria a tabela dbo.LocalHotel (locais onde se pica o cartão) e os 8 locais do hotel.
     1b. Cria a tabela dbo.AcessoPerfil (que locais cada profissão pode picar) com os valores iniciais.
     2. Liga dbo.Passagem a dbo.LocalHotel (o local passa a ser uma chave estrangeira em vez de
        uma lista fixa de 4 valores) e cria o índice para consultar passagens por local.
     3. Acrescenta a dbo.CartaoMagnetico a coluna IdUtilizador (dono do cartão de funcionário)
        e o perfil FUNCIONARIO a dbo.Utilizador.
     4. Os cartões dos gestores são só o 1 e o 2: todos os gestores partilham ambos.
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

/* Remove a regra antiga antes de configurar os cartões partilhados. */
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
   4. Cartões dos gestores: o 1 e o 2 são partilhados por todos os gestores.
      Não têm um dono individual. Os cartões antigos ficam desativados
      para preservar os registos de passagens.
   --------------------------------------------------------------------- */
UPDATE c
SET c.Ativo = 0, c.IdUtilizador = NULL
    FROM dbo.CartaoMagnetico c
JOIN dbo.Utilizador u ON u.IdUtilizador = c.IdUtilizador
WHERE u.Perfil = 'GESTOR' AND c.Numero NOT IN (1, 2);
GO

UPDATE dbo.CartaoMagnetico SET Ativo = 0
WHERE Mestre = 1 AND Numero NOT IN (1, 2);
GO

UPDATE dbo.CartaoMagnetico
SET Mestre = 1, Ativo = 1, IdUtilizador = NULL
WHERE Numero IN (1, 2);
GO

IF NOT EXISTS (SELECT 1 FROM dbo.CartaoMagnetico WHERE Numero = 1)
INSERT INTO dbo.CartaoMagnetico (Numero, Mestre, Ativo, IdUtilizador)
VALUES (1, 1, 1, NULL);
GO

IF NOT EXISTS (SELECT 1 FROM dbo.CartaoMagnetico WHERE Numero = 2)
INSERT INTO dbo.CartaoMagnetico (Numero, Mestre, Ativo, IdUtilizador)
VALUES (2, 1, 1, NULL);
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

SELECT u.Username, c.Numero AS Cartao, c.Ativo
FROM dbo.Utilizador u
         CROSS JOIN dbo.CartaoMagnetico c
WHERE u.Perfil = 'GESTOR' AND c.Numero IN (1, 2);
GO

PRINT N'Picagem de cartão completa: base de dados atualizada. Pode abrir a aplicação.';
GO
