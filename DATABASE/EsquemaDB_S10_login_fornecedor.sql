/* S10-04: o login não depende de maiúsculas ou minúsculas, nem no nome de utilizador nem no código
   do fornecedor. Só altera a coluna se ela tiver uma collation sensível (CS ou BIN); pode correr
   mais do que uma vez. */
SET XACT_ABORT ON;
GO

IF EXISTS (SELECT 1 FROM sys.columns
           WHERE object_id = OBJECT_ID(N'dbo.Utilizador') AND name = N'Username'
             AND (collation_name LIKE N'%[_]CS[_]%' OR collation_name LIKE N'%[_]BIN%'))
BEGIN
    BEGIN TRANSACTION;
    ALTER TABLE dbo.Utilizador DROP CONSTRAINT UQ_Utilizador_Username, CK_Utilizador_Username;
    ALTER TABLE dbo.Utilizador ALTER COLUMN Username NVARCHAR(50) COLLATE Latin1_General_CI_AS NOT NULL;
    ALTER TABLE dbo.Utilizador ADD CONSTRAINT UQ_Utilizador_Username UNIQUE (Username);
    ALTER TABLE dbo.Utilizador ADD CONSTRAINT CK_Utilizador_Username CHECK (LEN(LTRIM(RTRIM(Username))) > 0);
    COMMIT;
END
GO

IF EXISTS (SELECT 1 FROM sys.columns
           WHERE object_id = OBJECT_ID(N'dbo.Fornecedor') AND name = N'Nif'
             AND (collation_name LIKE N'%[_]CS[_]%' OR collation_name LIKE N'%[_]BIN%'))
BEGIN
    BEGIN TRANSACTION;
    ALTER TABLE dbo.Fornecedor DROP CONSTRAINT UQ_Fornecedor_Nif;
    ALTER TABLE dbo.Fornecedor ALTER COLUMN Nif NVARCHAR(20) COLLATE Latin1_General_CI_AS NOT NULL;
    ALTER TABLE dbo.Fornecedor ADD CONSTRAINT UQ_Fornecedor_Nif UNIQUE (Nif);
    COMMIT;
END
GO
