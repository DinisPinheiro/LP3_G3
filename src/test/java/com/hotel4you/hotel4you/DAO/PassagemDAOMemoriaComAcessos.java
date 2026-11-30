package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.PoliticaAcesso;
import com.hotel4you.hotel4you.Model.enums.Perfil;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * {@link PassagemDAOMemoria} com a tabela de acessos por perfil editável, <b>só para testes</b>:
 * faz o papel da tabela {@code dbo.AcessoPerfil}. Começa com os valores do script SQL.
 */
public class PassagemDAOMemoriaComAcessos extends PassagemDAOMemoria {

    private final Map<Perfil, Set<String>> acessos = new EnumMap<>(Perfil.class);

    public PassagemDAOMemoriaComAcessos() {
        PoliticaAcesso.acessosPorOmissao().forEach((perfil, locais) -> acessos.put(perfil, new HashSet<>(locais)));
    }

    /**
     * Muda os locais que a tabela dá a um perfil (um conjunto vazio apaga as linhas do perfil).
     *
     * @param perfil perfil a alterar
     * @param locais códigos dos locais permitidos
     */
    public void definirAcessos(Perfil perfil, Set<String> locais) {
        if (locais.isEmpty()) {
            acessos.remove(perfil);
        } else {
            acessos.put(perfil, new HashSet<>(locais));
        }
    }

    @Override
    public Map<Perfil, Set<String>> listarAcessosPorPerfil() {
        Map<Perfil, Set<String>> copia = new EnumMap<>(Perfil.class);
        acessos.forEach((perfil, locais) -> copia.put(perfil, new HashSet<>(locais)));
        return copia;
    }
}
