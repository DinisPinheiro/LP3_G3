package com.hotel4you.hotel4you.Utils;

import com.hotel4you.hotel4you.Model.enums.FormatoFicheiro;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/** Gravação dos ficheiros importados na pasta de importações. */
class PastaImportacoesTest {

    private static final LocalDateTime QUANDO = LocalDateTime.of(2026, 12, 12, 9, 5, 7);

    @TempDir
    Path pasta;

    private PastaImportacoes importacoes() {
        return new PastaImportacoes(pasta.resolve("importacoes"));
    }

    @Test
    void oNomeTemFornecedorDataEHora() throws IOException {
        String nome = importacoes().guardar("Product Hero, S.A.", QUANDO, FormatoFicheiro.XML, new byte[]{1, 2});

        assertEquals("Product-Hero--S-A-_20261212_090507.xml", nome);
        assertTrue(importacoes().existe(nome));
        assertEquals(2, importacoes().ler(nome).length);
    }

    @Test
    void doisFicheirosNoMesmoSegundoNaoSeSubstituem() throws IOException {
        String primeiro = importacoes().guardar("Hero", QUANDO, FormatoFicheiro.JSON, new byte[]{1});
        String segundo = importacoes().guardar("Hero", QUANDO, FormatoFicheiro.JSON, new byte[]{2});

        assertEquals("Hero_20261212_090507_2.json", segundo);
        assertEquals(1, importacoes().ler(primeiro)[0]);
        assertEquals(2, importacoes().ler(segundo)[0]);
    }

    @Test
    void apagarRemoveOFicheiro() throws IOException {
        String nome = importacoes().guardar("Hero", QUANDO, FormatoFicheiro.XML, new byte[]{1});

        importacoes().apagar(nome);

        assertFalse(importacoes().existe(nome));
    }

    @Test
    void ficheiroVazioENomeForaDaPastaSaoRecusados() {
        assertThrows(IllegalArgumentException.class,
                () -> importacoes().guardar("Hero", QUANDO, FormatoFicheiro.XML, new byte[0]));
        assertThrows(IllegalArgumentException.class, () -> importacoes().ler("../db.properties"));
    }
}
