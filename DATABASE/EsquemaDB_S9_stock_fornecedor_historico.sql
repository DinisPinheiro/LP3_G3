/* =====================================================================
   Hotel4You - S9-06 Stock por fornecedor
             - S9-08 Histórico de movimentos por produto

   O que faz:
     1. (S9-06) dbo.ArtigoFornecedor: a quantidade, o último preço e a última taxa que cada fornecedor
        tem de um produto. O produto (dbo.Artigo) é o produto mestre: quando dois fornecedores enviam o
        mesmo artigo, o produto não é apagado nem substituído e o stock mostra a quantidade de cada um.
        Os artigos que já tinham fornecedor ficam com uma linha desse fornecedor, com o stock atual.
     2. (S9-08) dbo.MovimentoStock.IdReserva: liga os consumos e as devoluções à reserva (o quarto
        vem da reserva). As entradas e as saídas manuais ficam sem reserva.
     3. (S9-08) O tipo de movimento passa a aceitar 'DEVOLUCAO': produto não consumível que volta ao
        stock disponível no check-out (fica no histórico; o stock real não muda).

   Pode ser corrido mais do que uma vez.
   ===================================================================== */
SET NOCOUNT ON;
GO

USE [2026_LP3_FEIRA_G3];
GO


/* ---------------------------------------------------------------------
   1. Stock de cada produto por fornecedor (S9-06)
      Quantidade: o que ainda há em stock deste fornecedor. As saídas e os consumos descontam
      primeiro aos fornecedores com a entrada mais antiga (UltimaEntrada).
   --------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.ArtigoFornecedor', N'U') IS NULL
CREATE TABLE dbo.ArtigoFornecedor (
    IdArtigo       INT            NOT NULL,
    IdFornecedor   INT            NOT NULL,
    Quantidade     INT            NOT NULL CONSTRAINT DF_ArtigoFornecedor_Quantidade DEFAULT (0),
    UltimaEntrada  DATETIME2(0)   NOT NULL CONSTRAINT DF_ArtigoFornecedor_UltimaEntrada DEFAULT (SYSDATETIME()),
    PrecoUnitario  DECIMAL(10,2)  NULL,
    UnidadePreco   NVARCHAR(20)   NULL,
    TaxaPercent    TINYINT        NULL,

    CONSTRAINT PK_ArtigoFornecedor PRIMARY KEY (IdArtigo, IdFornecedor),
    CONSTRAINT FK_ArtigoFornecedor_Artigo      FOREIGN KEY (IdArtigo)     REFERENCES dbo.Artigo (IdArtigo),
    CONSTRAINT FK_ArtigoFornecedor_Fornecedor  FOREIGN KEY (IdFornecedor) REFERENCES dbo.Fornecedor (IdFornecedor),
    CONSTRAINT CK_ArtigoFornecedor_Quantidade  CHECK (Quantidade >= 0),
    CONSTRAINT CK_ArtigoFornecedor_Preco       CHECK (PrecoUnitario >= 0 AND TaxaPercent <= 100)
);
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_ArtigoFornecedor_Fornecedor')
    CREATE INDEX IX_ArtigoFornecedor_Fornecedor ON dbo.ArtigoFornecedor (IdFornecedor);
GO

/* Os artigos que já tinham fornecedor ficam com uma linha desse fornecedor (o stock atual era todo dele). */
INSERT INTO dbo.ArtigoFornecedor (IdArtigo, IdFornecedor, Quantidade, UltimaEntrada, PrecoUnitario, UnidadePreco, TaxaPercent)
SELECT a.IdArtigo, a.IdFornecedor, a.QuantidadeAtual,
       ISNULL((SELECT MAX(m.DataHora) FROM dbo.MovimentoStock m
               WHERE m.IdArtigo = a.IdArtigo AND m.Tipo = 'ENTRADA'), SYSDATETIME()),
       a.PrecoUnitario, a.UnidadePreco, a.TaxaPercent
FROM dbo.Artigo a
WHERE a.IdFornecedor IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM dbo.ArtigoFornecedor af
                  WHERE af.IdArtigo = a.IdArtigo AND af.IdFornecedor = a.IdFornecedor);
GO


/* ---------------------------------------------------------------------
   2. Reserva do movimento (S9-08)
   --------------------------------------------------------------------- */
IF COL_LENGTH(N'dbo.MovimentoStock', N'IdReserva') IS NULL
    ALTER TABLE dbo.MovimentoStock ADD IdReserva INT NULL;
GO

IF NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name = N'FK_Movimento_Reserva')
    ALTER TABLE dbo.MovimentoStock ADD CONSTRAINT FK_Movimento_Reserva
        FOREIGN KEY (IdReserva) REFERENCES dbo.Reserva (IdReserva);
GO

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_MovimentoStock_Reserva')
    CREATE INDEX IX_MovimentoStock_Reserva ON dbo.MovimentoStock (IdReserva);
GO


/* ---------------------------------------------------------------------
   3. Novo tipo de movimento: DEVOLUCAO (S9-08)
   --------------------------------------------------------------------- */
IF EXISTS (SELECT 1 FROM sys.check_constraints
           WHERE name = N'CK_Movimento_Tipo'
             AND parent_object_id = OBJECT_ID(N'dbo.MovimentoStock')
             AND definition NOT LIKE N'%DEVOLUCAO%')
    ALTER TABLE dbo.MovimentoStock DROP CONSTRAINT CK_Movimento_Tipo;
GO

IF NOT EXISTS (SELECT 1 FROM sys.check_constraints
               WHERE name = N'CK_Movimento_Tipo' AND parent_object_id = OBJECT_ID(N'dbo.MovimentoStock'))
    ALTER TABLE dbo.MovimentoStock ADD CONSTRAINT CK_Movimento_Tipo
        CHECK (Tipo IN ('ENTRADA', 'UTILIZACAO', 'SAIDA', 'DEVOLUCAO'));
GO


/* ---------------------------------------------------------------------
   Verificação: stock de cada produto por fornecedor
   --------------------------------------------------------------------- */
SELECT a.Nome AS Produto, f.Nome AS Fornecedor, af.Quantidade, a.QuantidadeAtual AS StockReal
FROM dbo.ArtigoFornecedor af
JOIN dbo.Artigo a     ON a.IdArtigo = af.IdArtigo
JOIN dbo.Fornecedor f ON f.IdFornecedor = af.IdFornecedor
ORDER BY a.Nome, f.Nome;
GO

PRINT N'S9-06 e S9-08: stock por fornecedor e histórico de movimentos prontos.';
GO
