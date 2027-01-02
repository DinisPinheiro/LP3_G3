package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.Fornecedor;
import com.hotel4you.hotel4you.Model.Utilizador;
import com.hotel4you.hotel4you.Model.enums.Perfil;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** S10-04: procura da conta pelo código do fornecedor na base de dados. */
class LoginFornecedorDAOSQLTest extends PersistenciaBase {

    @Test
    void procuraAContaPeloCodigoSemDistinguirMaiusculas() {
        Utilizador conta = guardarUtilizador("producthero", Perfil.FORNECEDOR);
        fornecedorDAO.inserir(new Fornecedor(0, "ProductHero", "11PT920", "", "", "", "", conta.getId()));

        assertEquals(conta.getId(),
                utilizadorDAO.procurarAtivoPorCodigoFornecedor(" 11pt920 ").orElseThrow().getId());
        assertTrue(utilizadorDAO.procurarAtivoPorCodigoFornecedor("outro").isEmpty());

        conta.setAtivo(false);
        utilizadorDAO.atualizar(conta);
        assertTrue(utilizadorDAO.procurarAtivoPorCodigoFornecedor("11PT920").isEmpty());
    }
}
