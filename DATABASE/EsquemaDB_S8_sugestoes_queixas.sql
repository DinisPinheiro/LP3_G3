/* =====================================================================
   Hotel4You - S8-02 Sugestões e queixas dos clientes

   A tabela dbo.SugestaoReclamacao já existe desde o EsquemaDB_2 (tipo, descrição, data, estado,
   cliente, reserva e quem registou). Este script acrescenta o que falta para o gestor as tratar:

     1. Cria a tabela, se por acaso ainda não existir (igual à do EsquemaDB_2_1).
     2. DataTratamento e IdUtilizadorTratamento: quando e quem a marcou como tratada.
     3. Regra: uma sugestão ou queixa tratada (RESOLVIDA) tem sempre a data e quem a tratou.
     4. Índices para a consulta do gestor (filtros por estado e tipo) e para as de cada cliente.

   Estados: ABERTA (nova) -> EM_ANALISE (o gestor está a tratar) -> RESOLVIDA (no ecrã: "Tratada").
   Tipos:   SUGESTAO, RECLAMACAO (no ecrã: "Queixa").

   Pode ser executado mais do que uma vez.
   ===================================================================== */
SET NOCOUNT ON;
GO

USE [2026_LP3_FEIRA_G3];
GO


/* ---------------------------------------------------------------------
   1. Tabela (só se não existir)
   --------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.SugestaoReclamacao', N'U') IS NULL
CREATE TABLE dbo.SugestaoReclamacao (
    IdSugestao    INT IDENTITY(1,1)  NOT NULL,
    Tipo          VARCHAR(12)        NOT NULL,
    Descricao     NVARCHAR(1000)     NOT NULL,
    DataHora      DATETIME2(0)       NOT NULL CONSTRAINT DF_Sugestao_DataHora DEFAULT (SYSDATETIME()),
    Estado        VARCHAR(12)        NOT NULL CONSTRAINT DF_Sugestao_Estado DEFAULT ('ABERTA'),
    IdCliente     INT                NULL,
    IdReserva     INT                NULL,
    IdUtilizador  INT                NOT NULL,

    CONSTRAINT PK_SugestaoReclamacao PRIMARY KEY (IdSugestao),
    CONSTRAINT CK_Sugestao_Tipo   CHECK (Tipo IN ('SUGESTAO', 'RECLAMACAO')),
    CONSTRAINT CK_Sugestao_Estado CHECK (Estado IN ('ABERTA', 'EM_ANALISE', 'RESOLVIDA')),
    CONSTRAINT FK_Sugestao_Cliente    FOREIGN KEY (IdCliente)    REFERENCES dbo.Cliente (IdCliente),
    CONSTRAINT FK_Sugestao_Reserva    FOREIGN KEY (IdReserva)    REFERENCES dbo.Reserva (IdReserva),
    CONSTRAINT FK_Sugestao_Utilizador FOREIGN KEY (IdUtilizador) REFERENCES dbo.Utilizador (IdUtilizador)
);
GO


/* ---------------------------------------------------------------------
   2. Quando e quem a tratou
   --------------------------------------------------------------------- */
IF COL_LENGTH(N'dbo.SugestaoReclamacao', N'DataTratamento') IS NULL
    ALTER TABLE dbo.SugestaoReclamacao ADD DataTratamento DATETIME2(0) NULL;
GO

IF COL_LENGTH(N'dbo.SugestaoReclamacao', N'IdUtilizadorTratamento') IS NULL
    ALTER TABLE dbo.SugestaoReclamacao ADD IdUtilizadorTratamento INT NULL;
GO

IF NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name = N'FK_Sugestao_Tratamento')
    ALTER TABLE dbo.SugestaoReclamacao ADD CONSTRAINT FK_Sugestao_Tratamento
        FOREIGN KEY (IdUtilizadorTratamento) REFERENCES dbo.Utilizador (IdUtilizador);
GO


/* ---------------------------------------------------------------------
   3. Uma tratada tem sempre a data e quem a tratou
      (as que já estivessem RESOLVIDA sem estes dados ficam com a data de registo e quem a registou)
   --------------------------------------------------------------------- */
UPDATE dbo.SugestaoReclamacao
SET DataTratamento = DataHora, IdUtilizadorTratamento = IdUtilizador
WHERE Estado = 'RESOLVIDA' AND (DataTratamento IS NULL OR IdUtilizadorTratamento IS NULL);
GO

IF NOT EXISTS (SELECT 1 FROM sys.check_constraints WHERE name = N'CK_Sugestao_Tratamento')
    ALTER TABLE dbo.SugestaoReclamacao ADD CONSTRAINT CK_Sugestao_Tratamento
        CHECK (Estado <> 'RESOLVIDA' OR (DataTratamento IS NOT NULL AND IdUtilizadorTratamento IS NOT NULL));
GO


/* ---------------------------------------------------------------------
   4. Índices
   --------------------------------------------------------------------- */
IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_Sugestao_Estado_Tipo')
    CREATE INDEX IX_Sugestao_Estado_Tipo ON dbo.SugestaoReclamacao (Estado, Tipo, DataHora);
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_Sugestao_Cliente')
    CREATE INDEX IX_Sugestao_Cliente ON dbo.SugestaoReclamacao (IdCliente);
GO


/* ---------------------------------------------------------------------
   Verificação
   --------------------------------------------------------------------- */
SELECT Tipo, Estado, COUNT(*) AS Quantidade
FROM dbo.SugestaoReclamacao
GROUP BY Tipo, Estado
ORDER BY Tipo, Estado;
GO

PRINT N'S8-02: sugestões e queixas prontas (registo pelo rececionista, tratamento pelo gestor).';
GO
