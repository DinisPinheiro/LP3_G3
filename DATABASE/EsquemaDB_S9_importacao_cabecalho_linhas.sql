/* =====================================================================
   Hotel4You - Importação com cabeçalho e linhas

   Corre-se POR CIMA dos scripts anteriores. Pode ser corrido mais do que uma vez e não apaga nada.

   O ficheiro XML/JSON passa a ficar numa pasta; a base de dados guarda só o nome.
     1. dbo.ImportacaoFornecedor (cabeçalho): data da encomenda, moeda e totais.
     2. A coluna Conteudo passa a aceitar NULL: só as importações antigas a têm preenchida.
     3. dbo.ImportacaoFornecedorLinha: as linhas de cada importação.
   ===================================================================== */
SET NOCOUNT ON;
GO

USE [2026_LP3_FEIRA_G3];
GO

IF COL_LENGTH(N'dbo.ImportacaoFornecedor', N'DataEncomenda') IS NULL
    ALTER TABLE dbo.ImportacaoFornecedor ADD
        DataEncomenda  DATE          NULL,
        Moeda          NVARCHAR(3)   NULL,
        TotalLinhas    DECIMAL(14,2) NULL,
        TotalTaxas     DECIMAL(14,2) NULL,
        TotalComTaxas  DECIMAL(14,2) NULL;
GO

ALTER TABLE dbo.ImportacaoFornecedor ALTER COLUMN Conteudo VARBINARY(MAX) NULL;
GO

IF OBJECT_ID(N'dbo.ImportacaoFornecedorLinha', N'U') IS NULL
CREATE TABLE dbo.ImportacaoFornecedorLinha (
    IdLinha        INT IDENTITY(1,1)  NOT NULL,
    IdImportacao   INT                NOT NULL,
    Numero         INT                NOT NULL,
    CodigoProduto  NVARCHAR(40)       NOT NULL,
    Descricao      NVARCHAR(500)      NULL,
    Quantidade     INT                NOT NULL,
    Unidade        NVARCHAR(20)       NOT NULL,
    PrecoUnitario  DECIMAL(12,4)      NOT NULL,
    PorQuantidade  INT                NOT NULL,
    UnidadePreco   NVARCHAR(20)       NOT NULL,
    TaxaPercent    INT                NOT NULL,
    ValorSemTaxa   DECIMAL(14,2)      NOT NULL,
    ValorTaxa      DECIMAL(14,2)      NOT NULL,
    TotalLinha     DECIMAL(14,2)      NOT NULL,

    CONSTRAINT PK_ImportacaoLinha PRIMARY KEY (IdLinha),
    CONSTRAINT FK_ImportacaoLinha_Importacao FOREIGN KEY (IdImportacao)
        REFERENCES dbo.ImportacaoFornecedor (IdImportacao)
);
GO

PRINT N'Importação com cabeçalho e linhas configurada.';
GO
