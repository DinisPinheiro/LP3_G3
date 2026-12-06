package com.hotel4you.hotel4you.Model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testes unitários dos locais do hotel.
 */
class LocalHotelTest {

    @Test
    void localComPisoGuardaCodigoEmMaiusculasENome() {
        LocalHotel piscina = new LocalHotel(3, " piscina ", "Piscina", 1);

        assertEquals("PISCINA", piscina.getCodigo());
        assertEquals("Piscina", piscina.getNome());
        assertEquals(1, piscina.getPiso());
        assertFalse(piscina.isQuarto());
    }

    @Test
    void quartoNaoTemPisoProprio() {
        LocalHotel quarto = new LocalHotel(1, LocalHotel.QUARTO, "Quarto", 2);

        assertTrue(quarto.isQuarto());
        assertNull(quarto.getPiso());
    }

    @Test
    void localQueNaoEQuartoPrecisaDeUmPisoValido() {
        assertThrows(IllegalArgumentException.class, () -> new LocalHotel(0, "BAR", "Bar", null));
        assertThrows(IllegalArgumentException.class, () -> new LocalHotel(0, "BAR", "Bar", 7));
    }

    @Test
    void codigoENomeSaoObrigatorios() {
        assertThrows(IllegalArgumentException.class, () -> new LocalHotel(0, " ", "Bar", 0));
        assertThrows(IllegalArgumentException.class, () -> new LocalHotel(0, "BAR", null, 0));
    }

    @Test
    void doisLocaisComOMesmoCodigoSaoIguais() {
        assertEquals(new LocalHotel(1, "BAR", "Bar", 0), new LocalHotel(9, "bar", "Outro nome", 0));
    }

    @Test
    void toStringMostraONome() {
        assertEquals("Receção", new LocalHotel(5, LocalHotel.RECECAO, "Receção", 0).toString());
    }

    // ---------------------------------------------------------------- locais ligados a serviços

    @Test
    void restauranteEPiscinaExigemServicoPorOmissao() {
        assertTrue(new LocalHotel(2, LocalHotel.RESTAURANTE, "Restaurante", 1).isExigeServico());
        assertTrue(new LocalHotel(3, LocalHotel.PISCINA, "Piscina", 1).isExigeServico());
        assertFalse(new LocalHotel(6, LocalHotel.BAR, "Bar", 0).isExigeServico());
    }

    @Test
    void localCriadoPeloGestorPodeExigirServico() {
        assertTrue(new LocalHotel(0, "CAMPO_DE_PADEL", "Campo de padel", 1, true).isExigeServico());
        assertFalse(new LocalHotel(0, "CAMPO_DE_PADEL", "Campo de padel", 1, false).isExigeServico());
    }

    @Test
    void quartoNuncaExigeServico() {
        assertFalse(new LocalHotel(1, LocalHotel.QUARTO, "Quarto", null, true).isExigeServico());
    }

    @Test
    void codigoGeradoAPartirDoNomeFicaEmMaiusculasSemAcentos() {
        assertEquals("CAMPO_DE_PADEL", LocalHotel.gerarCodigo("Campo de padel"));
        assertEquals("RECECAO", LocalHotel.gerarCodigo("Receção"));
        assertEquals("SALA_DE_TENIS_2", LocalHotel.gerarCodigo("  Sala  de Ténis (2)! "));
    }

    @Test
    void nomeSemLetrasNemNumerosNaoGeraCodigo() {
        assertEquals("", LocalHotel.gerarCodigo("  ---  "));
        assertEquals("", LocalHotel.gerarCodigo(null));
    }

    @Test
    void codigoGeradoNuncaPassaOTamanhoMaximo() {
        String codigo = LocalHotel.gerarCodigo("Espaço de lazer com muitas atividades para toda a família");

        assertTrue(codigo.length() <= LocalHotel.MAX_CODIGO);
        assertFalse(codigo.endsWith("_"));
    }

    @Test
    void codigoMaiorQueOMaximoERecusado() {
        assertThrows(IllegalArgumentException.class, () -> new LocalHotel(0, "X".repeat(31), "Nome", 1));
    }
}
