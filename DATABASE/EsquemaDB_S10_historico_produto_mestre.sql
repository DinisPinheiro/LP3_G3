/* =====================================================================
   Hotel4You - S10-02 Stock e Histórico por Produto Mestre

   Corre-se POR CIMA dos scripts anteriores. Pode ser corrido mais do que uma vez e não apaga nada.
     1. Cada movimento passa a poder guardar o fornecedor e a encomenda.
     2. Preenche os movimentos antigos com o detalhe que já existe na base de dados.
        O que não der para saber com certeza fica vazio.
   ===================================================================== */
SET NOCOUNT ON;
GO

USE [2026_LP3_FEIRA_G3];
GO

IF COL_LENGTH(N'dbo.MovimentoStock', N'IdFornecedor') IS NULL
    ALTER TABLE dbo.MovimentoStock ADD IdFornecedor INT NULL;
GO
IF COL_LENGTH(N'dbo.MovimentoStock', N'IdEncomenda') IS NULL
    ALTER TABLE dbo.MovimentoStock ADD IdEncomenda INT NULL;
GO
IF NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name = N'FK_Movimento_Fornecedor')
    ALTER TABLE dbo.MovimentoStock ADD CONSTRAINT FK_Movimento_Fornecedor
        FOREIGN KEY (IdFornecedor) REFERENCES dbo.Fornecedor (IdFornecedor);
GO
IF NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name = N'FK_Movimento_Encomenda')
    ALTER TABLE dbo.MovimentoStock ADD CONSTRAINT FK_Movimento_Encomenda
        FOREIGN KEY (IdEncomenda) REFERENCES dbo.Encomenda (IdEncomenda);
GO

/* Entradas com encomenda: mesma data/hora, utilizador e produto. */
UPDATE m SET m.IdEncomenda = e.IdEncomenda, m.IdFornecedor = e.IdFornecedor
FROM dbo.MovimentoStock m
JOIN dbo.Encomenda e ON e.DataEntrada = m.DataHora AND e.IdUtilizador = m.IdUtilizador
WHERE m.Tipo = 'ENTRADA' AND m.IdEncomenda IS NULL
  AND EXISTS (SELECT 1 FROM dbo.EncomendaLinha l
              WHERE l.IdEncomenda = e.IdEncomenda AND l.IdArtigo = m.IdArtigo);
GO

/* Entradas sem encomenda: o fornecedor está escrito na justificação. */
UPDATE m SET m.IdFornecedor = f.IdFornecedor
FROM dbo.MovimentoStock m
JOIN dbo.Fornecedor f ON m.Justificacao = N'Entrada de ' + f.Nome
WHERE m.Tipo = 'ENTRADA' AND m.IdFornecedor IS NULL;
GO

/* Consumos e devoluções sem reserva: o número está escrito na justificação ("... n.º 5 (quarto 201)"). */
UPDATE m SET m.IdReserva = r.IdReserva
FROM dbo.MovimentoStock m
CROSS APPLY (SELECT CHARINDEX(N'n.º ', m.Justificacao) + 4 AS Inicio) i
CROSS APPLY (SELECT CASE WHEN m.Justificacao LIKE N'%reserva%n.º % (quarto %'
                         THEN TRY_CAST(SUBSTRING(m.Justificacao, i.Inicio,
                              CHARINDEX(N' (', m.Justificacao, i.Inicio) - i.Inicio) AS INT)
                    END AS Numero) n
JOIN dbo.Reserva r ON r.IdReserva = n.Numero
WHERE m.IdReserva IS NULL AND m.Tipo IN ('UTILIZACAO', 'DEVOLUCAO');
GO

/* Verificação: entradas que continuam sem fornecedor. */
SELECT IdMovimento, IdArtigo, Quantidade, DataHora, Justificacao
FROM dbo.MovimentoStock
WHERE Tipo = 'ENTRADA' AND IdFornecedor IS NULL;
GO
