package com.hotel4you.hotel4you.DAO;

import com.hotel4you.hotel4you.Model.LocalHotel;
import com.hotel4you.hotel4you.Model.Passagem;
import com.hotel4you.hotel4you.Model.PoliticaAcesso;
import com.hotel4you.hotel4you.Model.enums.Perfil;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Acesso aos locais do hotel (tabela {@code dbo.LocalHotel}) e às passagens de cartões
 * (tabela {@code dbo.Passagem}).
 */
public interface PassagemDAO {

    /**
     * Guarda uma passagem.
     *
     * @param passagem passagem a guardar (o local tem de existir em {@code dbo.LocalHotel})
     * @throws DAOException se não for possível guardar
     */
    void inserir(Passagem passagem);

    /**
     * @return todos os locais do hotel, pela ordem em que foram criados
     * @throws DAOException se não for possível ler
     */
    List<LocalHotel> listarLocais();

    /**
     * @param codigo código do local (ex.: {@code RESTAURANTE})
     * @return o local, ou vazio se não existir
     * @throws DAOException se não for possível ler
     */
    Optional<LocalHotel> procurarLocal(String codigo);

    /**
     * A tabela de acessos por perfil ({@code dbo.AcessoPerfil}): os códigos dos locais que cada perfil
     * (profissão) pode picar com o cartão de funcionário. Um perfil sem linhas na tabela não aparece no
     * resultado (não tem acesso a nenhum local).
     * <p>
     * Por omissão devolve os acessos de {@link PoliticaAcesso#acessosPorOmissao()}; o
     * {@link PassagemDAOSQL} lê-os da base de dados.
     *
     * @return os códigos dos locais permitidos a cada perfil
     * @throws DAOException se não for possível ler
     */
    default Map<Perfil, Set<String>> listarAcessosPorPerfil() {
        return PoliticaAcesso.acessosPorOmissao();
    }

    /**
     * @param numeroCartao número do cartão
     * @return passagens do cartão, da mais recente para a mais antiga
     * @throws DAOException se não for possível ler
     */
    List<Passagem> listarPorCartao(int numeroCartao);

    /**
     * @param numeroQuarto número do quarto (ex.: 202)
     * @return passagens de cartões nesse quarto, da mais recente para a mais antiga
     * @throws DAOException se não for possível ler
     */
    List<Passagem> listarPorQuarto(int numeroQuarto);

    /**
     * @param codigoLocal código do local (ex.: {@code PISCINA})
     * @return passagens de cartões nesse local, da mais recente para a mais antiga
     * @throws DAOException se não for possível ler
     */
    List<Passagem> listarPorLocal(String codigoLocal);
}