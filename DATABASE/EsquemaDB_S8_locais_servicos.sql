/* =====================================================================
   Hotel4You - Locais de serviços e picagem

   O que faz:
     1. Acrescenta a dbo.LocalHotel a coluna ExigeServico: 1 se o cartão de um cliente só abre o
        local quando a reserva tem um serviço ligado a esse local (restaurante e piscina ficam a 1;
        os locais que o gestor criar na janela "Configurar locais" ficam a 1 por omissão).
     2. Liga os serviços aos locais: acrescenta a dbo.Servico a coluna IdLocal (chave estrangeira
        para dbo.LocalHotel). NULL = serviço sem local.
     3. Liga os serviços que já existem ao seu local: "Jantar no restaurante" ao restaurante e
        "Piscina privada (hora)" à piscina.

   Como se usa depois:
     - O gestor cria locais (ex.: o campo de padel) em "Serviços e extras > Configurar locais".
     - Ao criar ou editar um serviço em "Serviços e extras", escolhe o local desse serviço.
     - O cartão do cliente só abre o local se a reserva tiver um serviço ligado a ele.
       As picagens ficam registadas em dbo.Passagem com o código do local e consultam-se por local.

   Precisa de EsquemaDB_S4_servicos_extras.sql e EsquemaDB_S6_picagem_completa.sql.
   Pode ser executado mais do que uma vez: só cria o que ainda não existe e não desfaz as
   escolhas do gestor.
   ===================================================================== */
SET NOCOUNT ON;
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
GO

USE [2026_LP3_FEIRA_G3];
GO

SELECT DB_NAME() AS BaseDeDadosAtual;   -- tem de ser 2026_LP3_FEIRA_G3 (a que a aplicação usa)
GO


/* ---------------------------------------------------------------------
   0. Confirma que as tabelas de que depende já existem
   --------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.LocalHotel', N'U') IS NULL OR OBJECT_ID(N'dbo.Servico', N'U') IS NULL
    RAISERROR(N'Faltam tabelas. Execute primeiro EsquemaDB_S4_servicos_extras.sql e EsquemaDB_S6_picagem_completa.sql.', 16, 1);
GO


/* ---------------------------------------------------------------------
   1. dbo.LocalHotel.ExigeServico
      Só se preenche quando a coluna é criada (restaurante e piscina a 1), para não desfazer
      alterações feitas depois pelo gestor.
   --------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.LocalHotel', N'U') IS NOT NULL AND COL_LENGTH(N'dbo.LocalHotel', N'ExigeServico') IS NULL
BEGIN
    ALTER TABLE dbo.LocalHotel
        ADD ExigeServico BIT NOT NULL CONSTRAINT DF_LocalHotel_ExigeServico DEFAULT (0);
END;
GO

IF COL_LENGTH(N'dbo.LocalHotel', N'ExigeServico') IS NOT NULL
   AND NOT EXISTS (SELECT 1 FROM dbo.LocalHotel WHERE ExigeServico = 1)
BEGIN
    EXEC (N'UPDATE dbo.LocalHotel SET ExigeServico = 1 WHERE Codigo IN (N''RESTAURANTE'', N''PISCINA'')');
END;
GO


/* ---------------------------------------------------------------------
   2. dbo.Servico.IdLocal: o local do hotel ligado ao serviço (NULL = sem local)
   --------------------------------------------------------------------- */
IF OBJECT_ID(N'dbo.Servico', N'U') IS NOT NULL AND COL_LENGTH(N'dbo.Servico', N'IdLocal') IS NULL
    ALTER TABLE dbo.Servico ADD IdLocal INT NULL;
GO

IF COL_LENGTH(N'dbo.Servico', N'IdLocal') IS NOT NULL
   AND NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name = N'FK_Servico_LocalHotel')
    ALTER TABLE dbo.Servico
        ADD CONSTRAINT FK_Servico_LocalHotel FOREIGN KEY (IdLocal) REFERENCES dbo.LocalHotel (IdLocal);
GO

IF COL_LENGTH(N'dbo.Servico', N'IdLocal') IS NOT NULL
   AND NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = N'IX_Servico_Local' AND object_id = OBJECT_ID(N'dbo.Servico'))
    CREATE INDEX IX_Servico_Local ON dbo.Servico (IdLocal);
GO


/* ---------------------------------------------------------------------
   3. Serviços que já existem passam a estar ligados ao seu local
      (só os que ainda não têm local, para respeitar o que o gestor já escolheu)
   --------------------------------------------------------------------- */
IF COL_LENGTH(N'dbo.Servico', N'IdLocal') IS NOT NULL
BEGIN
    EXEC (N'
        UPDATE s SET s.IdLocal = l.IdLocal
        FROM dbo.Servico s
        JOIN dbo.LocalHotel l ON l.Codigo = N''RESTAURANTE''
        WHERE s.IdLocal IS NULL AND s.Nome = N''Jantar no restaurante'';

        UPDATE s SET s.IdLocal = l.IdLocal
        FROM dbo.Servico s
        JOIN dbo.LocalHotel l ON l.Codigo = N''PISCINA''
        WHERE s.IdLocal IS NULL AND s.Nome = N''Piscina privada (hora)'';
    ');
END;
GO


/* ---------------------------------------------------------------------
   Exemplo (opcional, não corre): criar à mão o campo de padel e um serviço ligado a ele.
   O normal é fazê-lo na aplicação, em "Configurar locais" e "Serviços e extras".

   INSERT INTO dbo.LocalHotel (Codigo, Nome, Piso, ExigeServico)
   VALUES (N'CAMPO_DE_PADEL', N'Campo de padel', 1, 1);

   INSERT INTO dbo.Servico (Nome, Categoria, Descricao, Tipo, Valor, IdLocal)
   VALUES (N'Campo de padel (hora)', N'Desporto', N'Utilização do campo de padel por hora', 'SERVICO', 20.00,
           (SELECT IdLocal FROM dbo.LocalHotel WHERE Codigo = N'CAMPO_DE_PADEL'));
   --------------------------------------------------------------------- */


/* ---------------------------------------------------------------------
   4. Verificação
   --------------------------------------------------------------------- */
SELECT IdLocal, Codigo, Nome, Piso, ExigeServico FROM dbo.LocalHotel ORDER BY IdLocal;

SELECT s.Nome AS Servico, l.Nome AS Local
FROM dbo.Servico s
         LEFT JOIN dbo.LocalHotel l ON l.IdLocal = s.IdLocal
ORDER BY s.Tipo, s.Nome;
GO

PRINT N'Locais ligados aos serviços: base de dados atualizada. Pode abrir a aplicação.';
GO
