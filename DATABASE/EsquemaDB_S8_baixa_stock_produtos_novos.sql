/* =====================================================================
   Hotel4You - S8-01 Baixa de stock de produtos novos

   O defeito:
     Um produto novo acrescentado à configuração de um tipo de quarto (ex.: roupão nos quartos
     duplos) ficava guardado na base de dados (dbo.ConfigTipoQuarto_Produto), mas não dava baixa no
     stock no check-in. Os produtos que já lá estavam davam.

   A causa:
     O check-in dá baixa dos produtos do QUARTO (dbo.QuartoProduto), não dos do tipo. A configuração do
     tipo só passa para os quartos que a herdam (EquipamentosPersonalizados = 0).
     O script EsquemaDB_S6_config_tipo_quarto.sql criou as colunas PrecoPersonalizado e
     EquipamentosPersonalizados com DEFAULT (1). Por isso todos os quartos que já existiam ficaram
     marcados como "exceção", sem o gestor o ter escolhido, e nunca receberam os produtos novos do tipo.

   O que este script faz:
     1. Mostra, antes de corrigir, os produtos do tipo que faltam a cada quarto (o registo do defeito).
     2. Os quartos marcados como exceção que não têm nada de seu (todos os equipamentos e produtos
        estão na configuração do tipo, com as mesmas quantidades) voltam a herdar do tipo.
        Os quartos com algo de seu continuam exceções.
     3. Os quartos que herdam ficam com os equipamentos e produtos do tipo.
     4. Os quartos com o mesmo preço do tipo voltam a herdar o preço.
     5. Os quartos novos passam a herdar por omissão (DEFAULT 0).
     6. Mostra o resultado.

   Daqui em diante, a aplicação também junta os produtos novos do tipo aos quartos que são exceções
   (regra no model: Quarto.aplicarConfiguracao).

   Pode ser executado mais do que uma vez.
   ===================================================================== */
SET NOCOUNT ON;
GO

USE [2026_LP3_FEIRA_G3];
GO


/* ---------------------------------------------------------------------
   0. Confirma que a configuração por tipo de quarto já existe (S6-09)
   --------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.ConfigTipoQuarto', N'U') IS NULL
   OR OBJECT_ID(N'dbo.ConfigTipoQuarto_Produto', N'U') IS NULL
   OR COL_LENGTH(N'dbo.Quarto', N'EquipamentosPersonalizados') IS NULL
    RAISERROR(N'Execute primeiro EsquemaDB_S6_config_tipo_quarto.sql.', 16, 1);
GO


/* ---------------------------------------------------------------------
   1. Antes: produtos do tipo que faltam em cada quarto (são os que não davam baixa)
   --------------------------------------------------------------------- */
SELECT q.Numero, q.Tipo,
       CASE WHEN q.EquipamentosPersonalizados = 1 THEN N'exceção' ELSE N'herda do tipo' END AS Equipamentos,
       a.Nome AS ProdutoDoTipoEmFalta, cp.Quantidade
FROM dbo.Quarto q
JOIN dbo.ConfigTipoQuarto_Produto cp ON cp.Tipo = q.Tipo
JOIN dbo.Artigo a ON a.IdArtigo = cp.IdArtigo
WHERE NOT EXISTS (SELECT 1 FROM dbo.QuartoProduto qp
                  WHERE qp.IdQuarto = q.IdQuarto AND qp.IdArtigo = cp.IdArtigo)
ORDER BY q.Numero, a.Nome;
GO


/* ---------------------------------------------------------------------
   2 a 4. Corrige os quartos, tudo numa transação
   --------------------------------------------------------------------- */
BEGIN TRANSACTION;

-- 2. Exceções sem nada de seu voltam a herdar
UPDATE dbo.Quarto SET EquipamentosPersonalizados = 0
WHERE EquipamentosPersonalizados = 1
  AND Tipo IN (SELECT c.Tipo FROM dbo.ConfigTipoQuarto c)
  AND NOT EXISTS (SELECT 1 FROM dbo.Quarto_Equipamento qe
                  WHERE qe.IdQuarto = Quarto.IdQuarto
                    AND NOT EXISTS (SELECT 1 FROM dbo.ConfigTipoQuarto_Equipamento ce
                                    WHERE ce.Tipo = Quarto.Tipo AND ce.IdEquipamento = qe.IdEquipamento))
  AND NOT EXISTS (SELECT 1 FROM dbo.QuartoProduto qp
                  WHERE qp.IdQuarto = Quarto.IdQuarto
                    AND NOT EXISTS (SELECT 1 FROM dbo.ConfigTipoQuarto_Produto cp
                                    WHERE cp.Tipo = Quarto.Tipo AND cp.IdArtigo = qp.IdArtigo
                                      AND cp.Quantidade = qp.Quantidade));

-- 3. Quem herda fica com os equipamentos e produtos do tipo
DELETE FROM dbo.Quarto_Equipamento
WHERE IdQuarto IN (SELECT q.IdQuarto FROM dbo.Quarto q JOIN dbo.ConfigTipoQuarto c ON c.Tipo = q.Tipo
                   WHERE q.EquipamentosPersonalizados = 0);

INSERT INTO dbo.Quarto_Equipamento (IdQuarto, IdEquipamento)
SELECT q.IdQuarto, ce.IdEquipamento
FROM dbo.Quarto q
JOIN dbo.ConfigTipoQuarto_Equipamento ce ON ce.Tipo = q.Tipo
WHERE q.EquipamentosPersonalizados = 0;

DELETE FROM dbo.QuartoProduto
WHERE IdQuarto IN (SELECT q.IdQuarto FROM dbo.Quarto q JOIN dbo.ConfigTipoQuarto c ON c.Tipo = q.Tipo
                   WHERE q.EquipamentosPersonalizados = 0);

INSERT INTO dbo.QuartoProduto (IdQuarto, IdArtigo, Quantidade)
SELECT q.IdQuarto, cp.IdArtigo, cp.Quantidade
FROM dbo.Quarto q
JOIN dbo.ConfigTipoQuarto_Produto cp ON cp.Tipo = q.Tipo
WHERE q.EquipamentosPersonalizados = 0;

-- 4. Preço igual ao do tipo: volta a herdar
UPDATE dbo.Quarto SET PrecoPersonalizado = 0
WHERE PrecoPersonalizado = 1
  AND PrecoBase = (SELECT c.PrecoBase FROM dbo.ConfigTipoQuarto c WHERE c.Tipo = Quarto.Tipo);

COMMIT TRANSACTION;
GO


/* ---------------------------------------------------------------------
   5. Quartos novos herdam do tipo por omissão
   --------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.DF_Quarto_EquipPersonalizados', N'D') IS NOT NULL
    ALTER TABLE dbo.Quarto DROP CONSTRAINT DF_Quarto_EquipPersonalizados;
GO
ALTER TABLE dbo.Quarto ADD CONSTRAINT DF_Quarto_EquipPersonalizados DEFAULT (0) FOR EquipamentosPersonalizados;
GO

IF OBJECT_ID(N'dbo.DF_Quarto_PrecoPersonalizado', N'D') IS NOT NULL
    ALTER TABLE dbo.Quarto DROP CONSTRAINT DF_Quarto_PrecoPersonalizado;
GO
ALTER TABLE dbo.Quarto ADD CONSTRAINT DF_Quarto_PrecoPersonalizado DEFAULT (0) FOR PrecoPersonalizado;
GO


/* ---------------------------------------------------------------------
   6. Depois: o que cada quarto herda e os produtos do tipo que ainda faltam
      (só podem faltar a exceções verdadeiras, que o gestor decide no ecrã dos quartos)
   --------------------------------------------------------------------- */
SELECT q.Numero, q.Tipo,
       CASE WHEN q.PrecoPersonalizado = 1 THEN N'exceção' ELSE N'herda do tipo' END        AS Preco,
       CASE WHEN q.EquipamentosPersonalizados = 1 THEN N'exceção' ELSE N'herda do tipo' END AS Equipamentos,
       (SELECT COUNT(*) FROM dbo.QuartoProduto qp WHERE qp.IdQuarto = q.IdQuarto)          AS ProdutosStock
FROM dbo.Quarto q
ORDER BY q.Numero;

SELECT q.Numero, q.Tipo, a.Nome AS ProdutoDoTipoEmFalta
FROM dbo.Quarto q
JOIN dbo.ConfigTipoQuarto_Produto cp ON cp.Tipo = q.Tipo
JOIN dbo.Artigo a ON a.IdArtigo = cp.IdArtigo
WHERE NOT EXISTS (SELECT 1 FROM dbo.QuartoProduto qp
                  WHERE qp.IdQuarto = q.IdQuarto AND qp.IdArtigo = cp.IdArtigo)
ORDER BY q.Numero, a.Nome;
GO

PRINT N'S8-01: quartos corrigidos; os produtos do tipo passam a dar baixa no check-in.';
GO
