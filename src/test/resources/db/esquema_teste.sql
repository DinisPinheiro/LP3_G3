/* ============================================================================================
   Hotel4You - base de dados DE TESTE (S7-04, S8-06): isolada da base de dados de produção
   --------------------------------------------------------------------------------------------
   Script SQL que cria, numa base de dados H2 EM MEMÓRIA, as mesmas tabelas, chaves e restrições
   que a base de dados do ISEP tem depois de corridos os scripts da pasta DATABASE/
   (EsquemaDB_2_1 ... EsquemaDB_S9_stock_fornecedor_historico,
    EsquemaDB_S9_importacao_cabecalho_linhas).

   - É lido por BaseDadosH2.comEsquema(...), nos testes. Nunca toca no SQL Server do ISEP.
   - Cada teste cria a sua base de dados vazia a partir deste script e apaga-a no fim.
   - Só tem dados de referência (locais do hotel e valores das vistas), como a base de produção.
   - Está escrito em SQL do H2 (modo SQL Server). Quando se acrescenta uma tabela ou uma coluna
     num script de DATABASE/, acrescenta-se aqui também.
   ============================================================================================ */

CREATE SCHEMA IF NOT EXISTS dbo;

/* ---- Utilizadores ----------------------------------------------------------------------- */
CREATE TABLE dbo.Utilizador (
                                IdUtilizador  INT IDENTITY(1,1)       NOT NULL,
                                Username      VARCHAR_IGNORECASE(50)  NOT NULL,   -- ignora maiúsculas, como a collation do SQL Server
                                PasswordHash  VARCHAR(255)            NOT NULL,
                                Nome          VARCHAR(100)            NOT NULL,
                                Perfil        VARCHAR(30)             NOT NULL,
                                Ativo         BOOLEAN                 NOT NULL DEFAULT TRUE,
                                CONSTRAINT PK_Utilizador          PRIMARY KEY (IdUtilizador),
                                CONSTRAINT UQ_Utilizador_Username UNIQUE (Username),
                                CONSTRAINT CK_Utilizador_Perfil   CHECK (Perfil IN
                                                                         ('RECECIONISTA', 'GESTOR', 'EMPRESA_RESTAURACAO', 'FORNECEDOR', 'FUNCIONARIO')),
                                CONSTRAINT CK_Utilizador_Username CHECK (CHAR_LENGTH(TRIM(Username)) > 0)
);

/* ---- Equipamentos, quartos e vistas ----------------------------------------------------- */
CREATE TABLE dbo.Equipamento (
                                 IdEquipamento INT IDENTITY(1,1)  NOT NULL,
                                 Nome          VARCHAR(60)        NOT NULL,
                                 CONSTRAINT PK_Equipamento      PRIMARY KEY (IdEquipamento),
                                 CONSTRAINT UQ_Equipamento_Nome UNIQUE (Nome)
);

CREATE TABLE dbo.SuplementoVista (
                                     Vista  VARCHAR(20)   NOT NULL,
                                     Valor  DECIMAL(10,2) NOT NULL DEFAULT 0,
                                     CONSTRAINT PK_SuplementoVista        PRIMARY KEY (Vista),
                                     CONSTRAINT CK_SuplementoVista_Vista  CHECK (Vista IN ('NENHUMA', 'MAR', 'MONTANHA')),
                                     CONSTRAINT CK_SuplementoVista_Valor  CHECK (Valor >= 0),
                                     CONSTRAINT CK_SuplementoVista_Nenhum CHECK (Vista <> 'NENHUMA' OR Valor = 0)
);
INSERT INTO dbo.SuplementoVista (Vista, Valor) VALUES ('NENHUMA', 0.00), ('MAR', 20.00), ('MONTANHA', 15.00);

CREATE TABLE dbo.Quarto (
                            IdQuarto                   INT IDENTITY(1,1)  NOT NULL,
                            Numero                     INT                NOT NULL,
                            Piso                       TINYINT            NOT NULL,
                            Local                      VARCHAR(100)       NOT NULL DEFAULT '',
                            Tipo                       VARCHAR(20)        NOT NULL,
                            PrecoBase                  DECIMAL(10,2)      NOT NULL,
                            Vista                      VARCHAR(20)        NOT NULL DEFAULT 'NENHUMA',
                            Ativo                      BOOLEAN            NOT NULL DEFAULT TRUE,
                            PrecoPersonalizado         BOOLEAN            NOT NULL DEFAULT FALSE,
                            EquipamentosPersonalizados BOOLEAN            NOT NULL DEFAULT FALSE,
                            CONSTRAINT PK_Quarto        PRIMARY KEY (IdQuarto),
                            CONSTRAINT UQ_Quarto_Numero UNIQUE (Numero),
                            CONSTRAINT CK_Quarto_Piso   CHECK (Piso IN (2, 3)),
                            CONSTRAINT CK_Quarto_Numero CHECK (Numero BETWEEN Piso * 100 + 1 AND Piso * 100 + 10),
                            CONSTRAINT CK_Quarto_Tipo   CHECK (Tipo IN ('INDIVIDUAL', 'DUPLO', 'FAMILIA')),
                            CONSTRAINT CK_Quarto_Preco  CHECK (PrecoBase >= 0),
                            CONSTRAINT CK_Quarto_Vista  CHECK (Vista IN ('NENHUMA', 'MAR', 'MONTANHA'))
);

CREATE TABLE dbo.Quarto_Equipamento (
                                        IdQuarto      INT NOT NULL,
                                        IdEquipamento INT NOT NULL,
                                        CONSTRAINT PK_Quarto_Equipamento PRIMARY KEY (IdQuarto, IdEquipamento),
                                        CONSTRAINT FK_QuartoEquip_Quarto
                                            FOREIGN KEY (IdQuarto) REFERENCES dbo.Quarto (IdQuarto) ON DELETE CASCADE,
                                        CONSTRAINT FK_QuartoEquip_Equipamento
                                            FOREIGN KEY (IdEquipamento) REFERENCES dbo.Equipamento (IdEquipamento)
);

/* ---- Clientes e cartões ----------------------------------------------------------------- */
CREATE TABLE dbo.Cliente (
                             IdCliente     INT IDENTITY(1,1)  NOT NULL,
                             Nome          VARCHAR(100)       NOT NULL,
                             Nif           VARCHAR(20)        NOT NULL,
                             Contacto      VARCHAR(100)       NOT NULL DEFAULT '',
                             CONSTRAINT PK_Cliente     PRIMARY KEY (IdCliente),
                             CONSTRAINT UQ_Cliente_Nif UNIQUE (Nif)
);

CREATE TABLE dbo.CartaoMagnetico (
                                     IdCartao      INT IDENTITY(1,1)  NOT NULL,
                                     Numero        INT                NOT NULL,
                                     Mestre        BOOLEAN            NOT NULL DEFAULT FALSE,
                                     Ativo         BOOLEAN            NOT NULL DEFAULT TRUE,
                                     IdUtilizador  INT                NULL,
                                     CONSTRAINT PK_CartaoMagnetico        PRIMARY KEY (IdCartao),
                                     CONSTRAINT UQ_CartaoMagnetico_Numero UNIQUE (Numero),
                                     CONSTRAINT CK_CartaoMagnetico_Numero CHECK (Numero > 0),
                                     CONSTRAINT FK_Cartao_Utilizador      FOREIGN KEY (IdUtilizador) REFERENCES dbo.Utilizador (IdUtilizador)
);

/* ---- Reservas --------------------------------------------------------------------------- */
CREATE TABLE dbo.Reserva (
                             IdReserva       INT IDENTITY(1,1)  NOT NULL,
                             IdCliente       INT                NOT NULL,
                             IdQuarto        INT                NOT NULL,
                             DataEntrada     DATE               NOT NULL,
                             DataSaida       DATE               NOT NULL,
                             Estado          VARCHAR(15)        NOT NULL DEFAULT 'PENDENTE',
                             ValorTotal      DECIMAL(10,2)      NOT NULL DEFAULT 0,
                             DataCheckIn     TIMESTAMP(0)       NULL,         -- DATETIME2(0): sem frações de segundo
                             DataCheckOut    TIMESTAMP(0)       NULL,
                             DataCriacao     TIMESTAMP(0)       NOT NULL DEFAULT CURRENT_TIMESTAMP,
                             IdCartao        INT                NULL,
                             PrecoBaseNoite  DECIMAL(10,2)      NULL,
                             ValorVistaNoite DECIMAL(10,2)      NULL,
                             TicketEstacionamento UUID        NULL,
                             CONSTRAINT PK_Reserva          PRIMARY KEY (IdReserva),
                             CONSTRAINT FK_Reserva_Cliente  FOREIGN KEY (IdCliente) REFERENCES dbo.Cliente (IdCliente),
                             CONSTRAINT FK_Reserva_Quarto   FOREIGN KEY (IdQuarto)  REFERENCES dbo.Quarto (IdQuarto),
                             CONSTRAINT FK_Reserva_Cartao   FOREIGN KEY (IdCartao)  REFERENCES dbo.CartaoMagnetico (IdCartao),
                             CONSTRAINT CK_Reserva_Estado   CHECK (Estado IN ('PENDENTE', 'CHECK_IN', 'CHECK_OUT', 'CANCELADA')),
                             CONSTRAINT CK_Reserva_Datas    CHECK (DataSaida > DataEntrada),
                             CONSTRAINT CK_Reserva_Valor    CHECK (ValorTotal >= 0),
                             CONSTRAINT CK_Reserva_CheckOut CHECK (DataCheckOut IS NULL OR DataCheckIn IS NOT NULL),
                             CONSTRAINT CK_Reserva_CheckIn  CHECK (Estado <> 'CHECK_IN' OR IdCartao IS NOT NULL),
                             CONSTRAINT CK_Reserva_Precos   CHECK (PrecoBaseNoite >= 0 AND ValorVistaNoite >= 0)
);
CREATE INDEX IX_Reserva_Quarto_Datas ON dbo.Reserva (IdQuarto, DataEntrada, DataSaida);
CREATE INDEX IX_Reserva_Cliente      ON dbo.Reserva (IdCliente);

/* ---- Serviços e extras ------------------------------------------------------------------ */
CREATE TABLE dbo.Servico (
                             IdServico     INT IDENTITY(1,1)  NOT NULL,
                             Nome          VARCHAR(80)        NOT NULL,
                             Categoria     VARCHAR(40)        NOT NULL DEFAULT '',
                             Descricao     VARCHAR(200)       NOT NULL DEFAULT '',
                             Tipo          VARCHAR(10)        NOT NULL DEFAULT 'EXTRA',
                             Valor         DECIMAL(10,2)      NOT NULL,
                             Cobranca      VARCHAR(12)        NOT NULL DEFAULT 'POR_UNIDADE',
                             Ativo         BOOLEAN            NOT NULL DEFAULT TRUE,
                             IdLocal       INT                NULL,   -- local do hotel ligado ao serviço (FK criada depois de dbo.LocalHotel)
                             CONSTRAINT PK_Servico          PRIMARY KEY (IdServico),
                             CONSTRAINT UQ_Servico_Nome     UNIQUE (Nome),
                             CONSTRAINT CK_Servico_Valor    CHECK (Valor >= 0),
                             CONSTRAINT CK_Servico_Tipo     CHECK (Tipo IN ('SERVICO', 'EXTRA')),
                             CONSTRAINT CK_Servico_Cobranca CHECK (Cobranca IN ('POR_UNIDADE', 'POR_NOITE'))
);

CREATE TABLE dbo.ConsumoServico (
                                    IdConsumo     INT IDENTITY(1,1)  NOT NULL,
                                    IdReserva     INT                NOT NULL,
                                    IdServico     INT                NOT NULL,
                                    Quantidade    INT                NOT NULL,
                                    Data          DATE               NOT NULL DEFAULT CURRENT_DATE,
                                    ValorUnitario DECIMAL(10,2)      NOT NULL,
                                    Cobranca      VARCHAR(12)        NOT NULL,
                                    CONSTRAINT PK_ConsumoServico     PRIMARY KEY (IdConsumo),
                                    CONSTRAINT FK_Consumo_Reserva    FOREIGN KEY (IdReserva) REFERENCES dbo.Reserva (IdReserva),
                                    CONSTRAINT FK_Consumo_Servico    FOREIGN KEY (IdServico) REFERENCES dbo.Servico (IdServico),
                                    CONSTRAINT CK_Consumo_Quantidade CHECK (Quantidade > 0),
                                    CONSTRAINT CK_Consumo_Valor      CHECK (ValorUnitario >= 0),
                                    CONSTRAINT CK_Consumo_Cobranca   CHECK (Cobranca IN ('POR_UNIDADE', 'POR_NOITE'))
);
CREATE INDEX IX_ConsumoServico_Reserva ON dbo.ConsumoServico (IdReserva);

/* ---- Fornecedores e stock --------------------------------------------------------------- */
CREATE TABLE dbo.Fornecedor (
                                IdFornecedor  INT IDENTITY(1,1)  NOT NULL,
                                Nome          VARCHAR(100)       NOT NULL,
                                Nif           VARCHAR_IGNORECASE(20)NOT NULL,
                                Contacto      VARCHAR(100)       NOT NULL DEFAULT '',
                                Morada        VARCHAR(200)       NOT NULL DEFAULT '',
                                CodigoPostal  VARCHAR(20)        NOT NULL DEFAULT '',
                                Cidade        VARCHAR(100)       NOT NULL DEFAULT '',
                                IdUtilizador  INT                NULL,
                                CONSTRAINT PK_Fornecedor            PRIMARY KEY (IdFornecedor),
                                CONSTRAINT UQ_Fornecedor_Nif        UNIQUE (Nif),
                                CONSTRAINT UQ_Fornecedor_Utilizador UNIQUE NULLS DISTINCT (IdUtilizador),   -- vários NULL são permitidos (no SQL Server é um índice filtrado)
                                CONSTRAINT FK_Fornecedor_Utilizador FOREIGN KEY (IdUtilizador) REFERENCES dbo.Utilizador (IdUtilizador)
);

CREATE TABLE dbo.Artigo (
                            IdArtigo        INT IDENTITY(1,1)  NOT NULL,
                            Nome            VARCHAR(100)       NOT NULL,
                            Unidade         VARCHAR(20)        NOT NULL DEFAULT 'un',
                            QuantidadeAtual INT                NOT NULL DEFAULT 0,
                            IdFornecedor    INT                NULL,
                            PrecoUnitario   DECIMAL(10,2)      NULL,
                            UnidadePreco    VARCHAR(20)        NULL,
                            TaxaPercent     TINYINT            NULL,
                            Consumivel      BOOLEAN            NOT NULL DEFAULT FALSE,
                            UnidadesPorCaixa INT               NULL,         -- S7-02: conversão de caixa para unidades
                            CONSTRAINT PK_Artigo            PRIMARY KEY (IdArtigo),
                            CONSTRAINT UQ_Artigo_Nome       UNIQUE (Nome),
                            CONSTRAINT CK_Artigo_Qtd        CHECK (QuantidadeAtual >= 0),
                            CONSTRAINT CK_Artigo_UnidadesPorCaixa CHECK (UnidadesPorCaixa IS NULL OR (UnidadesPorCaixa >= 1 AND UnidadesPorCaixa <= 10000)),
                            CONSTRAINT CK_Artigo_Preco      CHECK (PrecoUnitario >= 0 AND TaxaPercent <= 100),
                            CONSTRAINT FK_Artigo_Fornecedor FOREIGN KEY (IdFornecedor) REFERENCES dbo.Fornecedor (IdFornecedor)
);

CREATE TABLE dbo.MovimentoStock (
                                    IdMovimento   INT IDENTITY(1,1)  NOT NULL,
                                    IdArtigo      INT                NOT NULL,
                                    IdUtilizador  INT                NOT NULL,
                                    Tipo          VARCHAR(12)        NOT NULL,
                                    Quantidade    INT                NOT NULL,
                                    DataHora      TIMESTAMP(0)       NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                    Justificacao  VARCHAR(200)       NOT NULL DEFAULT '',
                                    IdReserva     INT                NULL,       -- S9-08: reserva do consumo ou da devolução
                                    CONSTRAINT PK_MovimentoStock       PRIMARY KEY (IdMovimento),
                                    CONSTRAINT FK_Movimento_Artigo     FOREIGN KEY (IdArtigo)     REFERENCES dbo.Artigo (IdArtigo),
                                    CONSTRAINT FK_Movimento_Utilizador FOREIGN KEY (IdUtilizador) REFERENCES dbo.Utilizador (IdUtilizador),
                                    CONSTRAINT FK_Movimento_Reserva    FOREIGN KEY (IdReserva)    REFERENCES dbo.Reserva (IdReserva),
                                    CONSTRAINT CK_Movimento_Tipo       CHECK (Tipo IN ('ENTRADA', 'UTILIZACAO', 'SAIDA', 'DEVOLUCAO')),
                                    CONSTRAINT CK_Movimento_Quantidade CHECK (Quantidade > 0),
                                    CONSTRAINT CK_Movimento_Justificacao CHECK (Tipo <> 'SAIDA' OR CHAR_LENGTH(Justificacao) > 0)
);

/* S9-06: stock de cada produto por fornecedor (produto mestre). */
CREATE TABLE dbo.ArtigoFornecedor (
                                      IdArtigo       INT            NOT NULL,
                                      IdFornecedor   INT            NOT NULL,
                                      Quantidade     INT            NOT NULL DEFAULT 0,
                                      UltimaEntrada  TIMESTAMP(0)   NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                      PrecoUnitario  DECIMAL(10,2)  NULL,
                                      UnidadePreco   VARCHAR(20)    NULL,
                                      TaxaPercent    TINYINT        NULL,
                                      CONSTRAINT PK_ArtigoFornecedor PRIMARY KEY (IdArtigo, IdFornecedor),
                                      CONSTRAINT FK_ArtigoFornecedor_Artigo     FOREIGN KEY (IdArtigo)     REFERENCES dbo.Artigo (IdArtigo),
                                      CONSTRAINT FK_ArtigoFornecedor_Fornecedor FOREIGN KEY (IdFornecedor) REFERENCES dbo.Fornecedor (IdFornecedor),
                                      CONSTRAINT CK_ArtigoFornecedor_Quantidade CHECK (Quantidade >= 0),
                                      CONSTRAINT CK_ArtigoFornecedor_Preco      CHECK (PrecoUnitario >= 0 AND TaxaPercent <= 100)
);

CREATE TABLE dbo.Encomenda (
                               IdEncomenda     INT IDENTITY(1,1)  NOT NULL,
                               Numero          VARCHAR(30)        NOT NULL,
                               DataEncomenda   DATE               NOT NULL,
                               IdFornecedor    INT                NOT NULL,
                               IdUtilizador    INT                NOT NULL,
                               DataEntrada     TIMESTAMP(0)       NOT NULL DEFAULT CURRENT_TIMESTAMP,
                               Moeda           VARCHAR(3)         NOT NULL DEFAULT 'EUR',
                               TotalLinhas     DECIMAL(12,2)      NOT NULL,
                               TotalTaxas      DECIMAL(12,2)      NOT NULL,
                               TotalComTaxas   DECIMAL(12,2)      NOT NULL,
                               CONSTRAINT PK_Encomenda            PRIMARY KEY (IdEncomenda),
                               CONSTRAINT FK_Encomenda_Fornecedor FOREIGN KEY (IdFornecedor) REFERENCES dbo.Fornecedor (IdFornecedor),
                               CONSTRAINT FK_Encomenda_Utilizador FOREIGN KEY (IdUtilizador) REFERENCES dbo.Utilizador (IdUtilizador),
                               CONSTRAINT CK_Encomenda_Totais     CHECK (TotalLinhas >= 0 AND TotalTaxas >= 0
                                   AND TotalComTaxas = TotalLinhas + TotalTaxas)
);

CREATE TABLE dbo.EncomendaLinha (
                                    IdLinha            INT IDENTITY(1,1)  NOT NULL,
                                    IdEncomenda        INT                NOT NULL,
                                    Numero             INT                NOT NULL,
                                    CodigoProduto      VARCHAR(40)        NOT NULL,
                                    IdArtigo           INT                NOT NULL,
                                    Quantidade         INT                NOT NULL,
                                    Unidade            VARCHAR(20)        NOT NULL,
                                    QuantidadeCaixas   INT                NULL,
                                    QuantidadeUnidades INT                NULL,
                                    PrecoUnitario      DECIMAL(10,2)      NOT NULL,
                                    UnidadePreco       VARCHAR(20)        NOT NULL,
                                    TaxaPercent        TINYINT            NOT NULL,
                                    ValorSemTaxa       DECIMAL(12,2)      NOT NULL,
                                    ValorTaxa          DECIMAL(12,2)      NOT NULL,
                                    TotalLinha         DECIMAL(12,2)      NOT NULL,
                                    CONSTRAINT PK_EncomendaLinha            PRIMARY KEY (IdLinha),
                                    CONSTRAINT UQ_EncomendaLinha_Numero     UNIQUE (IdEncomenda, Numero),
                                    CONSTRAINT FK_EncomendaLinha_Encomenda  FOREIGN KEY (IdEncomenda) REFERENCES dbo.Encomenda (IdEncomenda),
                                    CONSTRAINT FK_EncomendaLinha_Artigo     FOREIGN KEY (IdArtigo)    REFERENCES dbo.Artigo (IdArtigo),
                                    CONSTRAINT CK_EncomendaLinha_Quantidade CHECK (Quantidade > 0),
                                    CONSTRAINT CK_EncomendaLinha_Valores    CHECK (PrecoUnitario >= 0 AND TaxaPercent <= 100
                                        AND ValorSemTaxa >= 0 AND ValorTaxa >= 0
                                        AND TotalLinha = ValorSemTaxa + ValorTaxa)
);

/* ---- Produtos nos quartos e nas reservas ------------------------------------------------ */
CREATE TABLE dbo.QuartoProduto (
                                   IdQuarto    INT  NOT NULL,
                                   IdArtigo    INT  NOT NULL,
                                   Quantidade  INT  NOT NULL,
                                   CONSTRAINT PK_QuartoProduto            PRIMARY KEY (IdQuarto, IdArtigo),
                                   CONSTRAINT FK_QuartoProduto_Quarto     FOREIGN KEY (IdQuarto) REFERENCES dbo.Quarto (IdQuarto) ON DELETE CASCADE,
                                   CONSTRAINT FK_QuartoProduto_Artigo     FOREIGN KEY (IdArtigo) REFERENCES dbo.Artigo (IdArtigo),
                                   CONSTRAINT CK_QuartoProduto_Quantidade CHECK (Quantidade > 0)
);

/* S7-01: produto do stock gasto por um serviço/extra */
CREATE TABLE dbo.ServicoProduto (
                                    IdServico   INT  NOT NULL,
                                    IdArtigo    INT  NOT NULL,
                                    Quantidade  INT  NOT NULL,
                                    CONSTRAINT PK_ServicoProduto            PRIMARY KEY (IdServico),
                                    CONSTRAINT FK_ServicoProduto_Servico    FOREIGN KEY (IdServico) REFERENCES dbo.Servico (IdServico) ON DELETE CASCADE,
                                    CONSTRAINT FK_ServicoProduto_Artigo     FOREIGN KEY (IdArtigo)  REFERENCES dbo.Artigo (IdArtigo),
                                    CONSTRAINT CK_ServicoProduto_Quantidade CHECK (Quantidade > 0)
);

CREATE TABLE dbo.ReservaProduto (
                                    IdReservaProduto  INT IDENTITY(1,1)  NOT NULL,
                                    IdReserva         INT                NOT NULL,
                                    IdArtigo          INT                NOT NULL,
                                    Quantidade        INT                NOT NULL,
                                    CONSTRAINT PK_ReservaProduto            PRIMARY KEY (IdReservaProduto),
                                    CONSTRAINT FK_ReservaProduto_Reserva    FOREIGN KEY (IdReserva) REFERENCES dbo.Reserva (IdReserva),
                                    CONSTRAINT FK_ReservaProduto_Artigo     FOREIGN KEY (IdArtigo)  REFERENCES dbo.Artigo (IdArtigo),
                                    CONSTRAINT CK_ReservaProduto_Quantidade CHECK (Quantidade > 0)
);

/* ---- Configuração por tipo de quarto ---------------------------------------------------- */
CREATE TABLE dbo.ConfigTipoQuarto (
                                      Tipo       VARCHAR(20)    NOT NULL,
                                      PrecoBase  DECIMAL(10,2)  NOT NULL,
                                      CONSTRAINT PK_ConfigTipoQuarto       PRIMARY KEY (Tipo),
                                      CONSTRAINT CK_ConfigTipoQuarto_Tipo  CHECK (Tipo IN ('INDIVIDUAL', 'DUPLO', 'FAMILIA')),
                                      CONSTRAINT CK_ConfigTipoQuarto_Preco CHECK (PrecoBase >= 0)
);

CREATE TABLE dbo.ConfigTipoQuarto_Equipamento (
                                                  Tipo           VARCHAR(20) NOT NULL,
                                                  IdEquipamento  INT         NOT NULL,
                                                  CONSTRAINT PK_ConfigTipoQuarto_Equipamento PRIMARY KEY (Tipo, IdEquipamento),
                                                  CONSTRAINT FK_ConfigTipoEquip_Tipo
                                                      FOREIGN KEY (Tipo) REFERENCES dbo.ConfigTipoQuarto (Tipo) ON DELETE CASCADE,
                                                  CONSTRAINT FK_ConfigTipoEquip_Equipamento
                                                      FOREIGN KEY (IdEquipamento) REFERENCES dbo.Equipamento (IdEquipamento)
);

CREATE TABLE dbo.ConfigTipoQuarto_Produto (
                                              Tipo        VARCHAR(20) NOT NULL,
                                              IdArtigo    INT         NOT NULL,
                                              Quantidade  INT         NOT NULL,
                                              CONSTRAINT PK_ConfigTipoQuarto_Produto PRIMARY KEY (Tipo, IdArtigo),
                                              CONSTRAINT FK_ConfigTipoProd_Tipo
                                                  FOREIGN KEY (Tipo) REFERENCES dbo.ConfigTipoQuarto (Tipo) ON DELETE CASCADE,
                                              CONSTRAINT FK_ConfigTipoProd_Artigo
                                                  FOREIGN KEY (IdArtigo) REFERENCES dbo.Artigo (IdArtigo),
                                              CONSTRAINT CK_ConfigTipoProd_Quantidade CHECK (Quantidade > 0)
);

/* ---- Picagem de cartões ----------------------------------------------------------------- */
CREATE TABLE dbo.LocalHotel (
                                IdLocal INT IDENTITY(1,1) NOT NULL,
                                Codigo  VARCHAR(30)       NOT NULL,
                                Nome    VARCHAR(60)       NOT NULL,
                                Piso    SMALLINT          NULL,
                                ExigeServico BOOLEAN      NOT NULL DEFAULT FALSE,
                                CONSTRAINT PK_LocalHotel        PRIMARY KEY (IdLocal),
                                CONSTRAINT UQ_LocalHotel_Codigo UNIQUE (Codigo),
                                CONSTRAINT CK_LocalHotel_Piso   CHECK (Piso BETWEEN -1 AND 3),
                                CONSTRAINT CK_LocalHotel_Quarto CHECK ((Codigo = 'QUARTO' AND Piso IS NULL)
                                    OR (Codigo <> 'QUARTO' AND Piso IS NOT NULL))
);
INSERT INTO dbo.LocalHotel (Codigo, Nome, Piso, ExigeServico) VALUES
                                                                  ('QUARTO',       'Quarto',               NULL, FALSE),
                                                                  ('RESTAURANTE',  'Restaurante',          1,    TRUE),
                                                                  ('PISCINA',      'Piscina',              1,    TRUE),
                                                                  ('COZINHA',      'Cozinha',              1,    FALSE),
                                                                  ('RECECAO',      'Receção',              0,    FALSE),
                                                                  ('BAR',          'Bar',                  0,    FALSE),
                                                                  ('CONFERENCIAS', 'Sala de conferências', 0,    FALSE),
                                                                  ('ARMAZEM',      'Armazém',              -1,   FALSE);

/* Locais ligados aos serviços: dbo.Servico.IdLocal (igual a EsquemaDB_S8_locais_servicos.sql) */
ALTER TABLE dbo.Servico ADD CONSTRAINT FK_Servico_LocalHotel FOREIGN KEY (IdLocal) REFERENCES dbo.LocalHotel (IdLocal);

/* S7-06: que locais cada perfil pode picar (valores iniciais iguais aos de EsquemaDB_S6_picagem_completa.sql) */
CREATE TABLE dbo.AcessoPerfil (
                                  Perfil      VARCHAR(30)  NOT NULL,
                                  CodigoLocal VARCHAR(30)  NOT NULL,
                                  CONSTRAINT PK_AcessoPerfil PRIMARY KEY (Perfil, CodigoLocal),
                                  CONSTRAINT FK_AcessoPerfil_LocalHotel FOREIGN KEY (CodigoLocal) REFERENCES dbo.LocalHotel (Codigo)
);
INSERT INTO dbo.AcessoPerfil (Perfil, CodigoLocal) VALUES
                                                       ('GESTOR', 'QUARTO'), ('GESTOR', 'RESTAURANTE'), ('GESTOR', 'PISCINA'), ('GESTOR', 'COZINHA'),
                                                       ('GESTOR', 'RECECAO'), ('GESTOR', 'BAR'), ('GESTOR', 'CONFERENCIAS'), ('GESTOR', 'ARMAZEM'),
                                                       ('RECECIONISTA', 'RECECAO'),
                                                       ('EMPRESA_RESTAURACAO', 'BAR'), ('EMPRESA_RESTAURACAO', 'COZINHA'), ('EMPRESA_RESTAURACAO', 'RESTAURANTE'),
                                                       ('FUNCIONARIO', 'QUARTO'), ('FUNCIONARIO', 'RESTAURANTE'), ('FUNCIONARIO', 'COZINHA'),
                                                       ('FORNECEDOR', 'ARMAZEM');

CREATE TABLE dbo.Passagem (
                              IdPassagem INT IDENTITY(1,1) NOT NULL,
                              IdCartao   INT               NOT NULL,
                              IdQuarto   INT               NULL,
                              Local      VARCHAR(30)       NOT NULL,
                              DataHora   TIMESTAMP(0)      NOT NULL DEFAULT CURRENT_TIMESTAMP,
                              CONSTRAINT PK_Passagem           PRIMARY KEY (IdPassagem),
                              CONSTRAINT FK_Passagem_Cartao    FOREIGN KEY (IdCartao) REFERENCES dbo.CartaoMagnetico (IdCartao),
                              CONSTRAINT FK_Passagem_Quarto    FOREIGN KEY (IdQuarto) REFERENCES dbo.Quarto (IdQuarto),
                              CONSTRAINT FK_Passagem_LocalHotel FOREIGN KEY (Local)   REFERENCES dbo.LocalHotel (Codigo)
);
CREATE INDEX IX_Passagem_Cartao ON dbo.Passagem (IdCartao, DataHora);
CREATE INDEX IX_Passagem_Quarto ON dbo.Passagem (IdQuarto, DataHora);

/* ---- Importações dos fornecedores (XML e JSON) e XSD ------------------------------------ */
CREATE TABLE dbo.ImportacaoFornecedor (
                                          IdImportacao     INT IDENTITY(1,1)  NOT NULL,
                                          IdFornecedor     INT                NOT NULL,
                                          NomeFicheiro     VARCHAR(260)       NOT NULL,
                                          NumeroEncomenda  VARCHAR(50)        NOT NULL,
                                          Conteudo         VARBINARY(1048576) NULL,      -- só nas importações antigas
                                          DataEncomenda    DATE               NULL,
                                          Moeda            VARCHAR(3)         NULL,
                                          TotalLinhas      DECIMAL(14,2)      NULL,
                                          TotalTaxas       DECIMAL(14,2)      NULL,
                                          TotalComTaxas    DECIMAL(14,2)      NULL,
                                          Formato          VARCHAR(10)        NOT NULL DEFAULT 'XML',
                                          Estado           VARCHAR(10)        NOT NULL DEFAULT 'PENDENTE',
                                          DataImportacao   TIMESTAMP(0)       NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                          IdDecisor        INT                NULL,
                                          DataDecisao      TIMESTAMP(0)       NULL,
                                          CONSTRAINT PK_ImportacaoFornecedor  PRIMARY KEY (IdImportacao),
                                          CONSTRAINT FK_Importacao_Fornecedor FOREIGN KEY (IdFornecedor) REFERENCES dbo.Fornecedor (IdFornecedor),
                                          CONSTRAINT FK_Importacao_Decisor    FOREIGN KEY (IdDecisor)    REFERENCES dbo.Utilizador (IdUtilizador),
                                          CONSTRAINT UQ_Importacao_Fornecedor_Encomenda UNIQUE (IdFornecedor, NumeroEncomenda),
                                          CONSTRAINT CK_Importacao_Formato    CHECK (Formato IN ('XML', 'JSON')),
                                          CONSTRAINT CK_Importacao_Estado     CHECK (Estado IN ('PENDENTE', 'APROVADO', 'REJEITADO')),
                                          CONSTRAINT CK_Importacao_Decisao    CHECK ((Estado = 'PENDENTE' AND IdDecisor IS NULL AND DataDecisao IS NULL)
                                              OR (Estado <> 'PENDENTE' AND IdDecisor IS NOT NULL AND DataDecisao IS NOT NULL))
);

CREATE TABLE dbo.ImportacaoFornecedorLinha (
                                               IdLinha        INT IDENTITY(1,1)  NOT NULL,
                                               IdImportacao   INT                NOT NULL,
                                               Numero         INT                NOT NULL,
                                               CodigoProduto  VARCHAR(40)        NOT NULL,
                                               Descricao      VARCHAR(500)       NULL,
                                               Quantidade     INT                NOT NULL,
                                               Unidade        VARCHAR(20)        NOT NULL,
                                               PrecoUnitario  DECIMAL(12,4)      NOT NULL,
                                               PorQuantidade  INT                NOT NULL,
                                               UnidadePreco   VARCHAR(20)        NOT NULL,
                                               TaxaPercent    INT                NOT NULL,
                                               ValorSemTaxa   DECIMAL(14,2)      NOT NULL,
                                               ValorTaxa      DECIMAL(14,2)      NOT NULL,
                                               TotalLinha     DECIMAL(14,2)      NOT NULL,
                                               CONSTRAINT PK_ImportacaoLinha PRIMARY KEY (IdLinha),
                                               CONSTRAINT FK_ImportacaoLinha_Importacao FOREIGN KEY (IdImportacao)
                                                   REFERENCES dbo.ImportacaoFornecedor (IdImportacao)
);

CREATE TABLE dbo.FicheiroXsd (
                                 IdXsd            INT IDENTITY(1,1)  NOT NULL,
                                 IdFornecedor     INT                NULL,
                                 NomeFicheiro     VARCHAR(260)       NOT NULL,
                                 Conteudo         VARBINARY(1048576) NOT NULL,
                                 DataImportacao   TIMESTAMP(0)       NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                 IdUtilizador     INT                NOT NULL,
                                 CONSTRAINT PK_FicheiroXsd            PRIMARY KEY (IdXsd),
                                 CONSTRAINT FK_FicheiroXsd_Fornecedor FOREIGN KEY (IdFornecedor) REFERENCES dbo.Fornecedor (IdFornecedor),
                                 CONSTRAINT FK_FicheiroXsd_Utilizador FOREIGN KEY (IdUtilizador) REFERENCES dbo.Utilizador (IdUtilizador)
);

/* ---- Sugestões e reclamações (liga ao cliente e à reserva) ------------------------------ */
CREATE TABLE dbo.SugestaoReclamacao (
                                        IdSugestao    INT IDENTITY(1,1)  NOT NULL,
                                        Tipo          VARCHAR(12)        NOT NULL,
                                        Descricao     VARCHAR(1000)      NOT NULL,
                                        DataHora      TIMESTAMP(0)       NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                        Estado        VARCHAR(12)        NOT NULL DEFAULT 'ABERTA',
                                        IdCliente     INT                NULL,
                                        IdReserva     INT                NULL,
                                        IdUtilizador  INT                NOT NULL,
                                        DataTratamento         TIMESTAMP(0)  NULL,   -- S8-02
                                        IdUtilizadorTratamento INT           NULL,   -- S8-02
                                        CONSTRAINT PK_SugestaoReclamacao  PRIMARY KEY (IdSugestao),
                                        CONSTRAINT CK_Sugestao_Tipo       CHECK (Tipo IN ('SUGESTAO', 'RECLAMACAO')),
                                        CONSTRAINT CK_Sugestao_Estado     CHECK (Estado IN ('ABERTA', 'EM_ANALISE', 'RESOLVIDA')),
                                        CONSTRAINT FK_Sugestao_Cliente    FOREIGN KEY (IdCliente)    REFERENCES dbo.Cliente (IdCliente),
                                        CONSTRAINT FK_Sugestao_Reserva    FOREIGN KEY (IdReserva)    REFERENCES dbo.Reserva (IdReserva),
                                        CONSTRAINT FK_Sugestao_Utilizador FOREIGN KEY (IdUtilizador) REFERENCES dbo.Utilizador (IdUtilizador),
                                        CONSTRAINT FK_Sugestao_Tratamento FOREIGN KEY (IdUtilizadorTratamento) REFERENCES dbo.Utilizador (IdUtilizador),
                                        CONSTRAINT CK_Sugestao_Tratamento CHECK (Estado <> 'RESOLVIDA'
                                            OR (DataTratamento IS NOT NULL AND IdUtilizadorTratamento IS NOT NULL))
);

-- S10-02: origem das entradas (fornecedor e encomenda) em cada movimento
ALTER TABLE dbo.MovimentoStock ADD COLUMN IdFornecedor INT NULL;
ALTER TABLE dbo.MovimentoStock ADD COLUMN IdEncomenda INT NULL;
ALTER TABLE dbo.MovimentoStock ADD CONSTRAINT FK_Movimento_Fornecedor
    FOREIGN KEY (IdFornecedor) REFERENCES dbo.Fornecedor (IdFornecedor);
ALTER TABLE dbo.MovimentoStock ADD CONSTRAINT FK_Movimento_Encomenda
    FOREIGN KEY (IdEncomenda) REFERENCES dbo.Encomenda (IdEncomenda);
