/* =====================================================================
   Hotel4You - S10 Estacionamento
   Guarda na reserva apenas o ticket ID da API. Pode ser corrido mais do que uma vez.
   ===================================================================== */
USE [2026_LP3_FEIRA_G3];
GO

IF COL_LENGTH(N'dbo.Reserva', N'TicketEstacionamento') IS NULL
    ALTER TABLE dbo.Reserva ADD TicketEstacionamento UNIQUEIDENTIFIER NULL;
GO
