USE [2026_LP3_FEIRA_G3];
GO

-- Desassocia os extras de quarto dos locais.
UPDATE dbo.Servico
SET IdLocal = NULL
WHERE Tipo = 'EXTRA'
  AND IdLocal IS NOT NULL;
GO