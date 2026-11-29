package com.hotel4you.hotel4you.Utils;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Testes do registo dos tempos de resposta em CSV (S7-05). */
class RegistoTemposTest {

    @Test
    void linhaSeparaOTempoDaLigacaoDoTempoDaConsulta() {
        String linha = RegistoTempos.linha(LocalDateTime.of(2026, 11, 29, 14, 5, 0), "dados móveis",
                "Reservas ativas", "ok", 1200, 900, 1, 0);

        assertEquals("2026-11-29 14:05:00;dados móveis;Reservas ativas;ok;1200;900;300;1;0", linha);
    }

    @Test
    void textoComPontoEVirgulaNaoEstragaAsColunas() {
        String linha = RegistoTempos.linha(LocalDateTime.of(2026, 11, 29, 14, 5, 0), "casa",
                "Stock; fornecedores", "ok", 50, 0, 0, 1);

        assertEquals(9, linha.split(";").length);
    }

    @Test
    void ficheiroNovoComecaComOCabecalhoEGuardaAsLinhasPorOrdem(@TempDir Path pasta) throws IOException {
        Path ficheiro = pasta.resolve("logs").resolve("tempos.csv");

        RegistoTempos.registar(ficheiro, "linha 1");
        RegistoTempos.registar(ficheiro, "linha 2");

        List<String> linhas = Files.readAllLines(ficheiro, StandardCharsets.UTF_8);
        assertEquals(List.of(RegistoTempos.CABECALHO, "linha 1", "linha 2"), linhas);
    }
}
