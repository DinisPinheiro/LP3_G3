package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.Model.enums.Perfil;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Testes do perfil "Funcionário" (quartos, restaurante e cozinha), S6-06.
 */
class UtilizadorPerfilFuncionarioTest {

    @Test
    void perfilFuncionarioTemONomeParaMostrar() {
        assertEquals("Funcionário", Perfil.FUNCIONARIO.getNome());
    }

    @Test
    void funcionarioPodeAcederAosPisosUmDoisETres() {
        Utilizador funcionario = new Utilizador(1, "limpeza", "hash", "Limpeza", Perfil.FUNCIONARIO, true);

        assertTrue(funcionario.podeAcederAoPiso(1));
        assertTrue(funcionario.podeAcederAoPiso(2));
        assertTrue(funcionario.podeAcederAoPiso(3));
        assertFalse(funcionario.podeAcederAoPiso(0));
        assertFalse(funcionario.podeAcederAoPiso(-1));
    }
}
