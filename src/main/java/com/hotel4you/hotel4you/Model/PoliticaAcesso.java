package com.hotel4you.hotel4you.Model;

import com.hotel4you.hotel4you.Model.enums.EstadoReserva;
import com.hotel4you.hotel4you.Model.enums.Perfil;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Regras de acesso a cada local do hotel (S6-06), para os três tipos de cartão:
 * <ul>
 *   <li><b>Cartão mestre</b>: acede a todos os locais. É o cartão dos gestores (números 1 a 99);</li>
 *   <li><b>Cartão de funcionário</b>: os locais dependem do perfil (profissão) do dono e vêm da
 *       tabela de acessos por perfil ({@code dbo.AcessoPerfil}, lida pelo
 *       {@link com.hotel4you.hotel4you.DAO.PassagemDAO#listarAcessosPorPerfil()}). Os valores por omissão
 *       (os que o script SQL grava) estão em {@link #acessosPorOmissao()}: o gestor acede a todos; o
 *       rececionista só à receção; o cozinheiro (empresa de restauração) ao bar, à cozinha e ao
 *       restaurante; o funcionário aos quartos, ao restaurante e à cozinha; o fornecedor ao armazém;</li>
 *   <li><b>Cartão de cliente</b>: só com uma reserva em check-in. Abre o quarto da reserva e, nos locais que
 *       exigem serviço ({@link LocalHotel#isExigeServico()}: restaurante, piscina e os locais que o gestor
 *       liga a um serviço, como o campo de padel), só se a reserva tiver um serviço ligado a esse local;
 *       nos outros locais, só os pisos que o cartão permite ({@link CartaoMagnetico#temAcessoAoPiso(int)});
 *       nunca a cozinha.</li>
 * </ul>
 * É só lógica, sem base de dados nem ecrãs: o controller reúne os dados e esta classe decide.
 */
public final class PoliticaAcesso {

    private static final Set<String> TODOS_OS_LOCAIS = Set.of(
            LocalHotel.QUARTO, LocalHotel.RESTAURANTE, LocalHotel.PISCINA, LocalHotel.COZINHA,
            LocalHotel.RECECAO, LocalHotel.BAR, LocalHotel.CONFERENCIAS, LocalHotel.ARMAZEM);

    /** Locais (códigos de {@link LocalHotel}) a que cada perfil pode aceder, por omissão. */
    private static final Map<Perfil, Set<String>> LOCAIS_POR_PERFIL = new EnumMap<>(Perfil.class);

    static {
        LOCAIS_POR_PERFIL.put(Perfil.GESTOR, TODOS_OS_LOCAIS);
        LOCAIS_POR_PERFIL.put(Perfil.RECECIONISTA, Set.of(LocalHotel.RECECAO));
        LOCAIS_POR_PERFIL.put(Perfil.EMPRESA_RESTAURACAO,
                Set.of(LocalHotel.BAR, LocalHotel.COZINHA, LocalHotel.RESTAURANTE));
        LOCAIS_POR_PERFIL.put(Perfil.FUNCIONARIO,
                Set.of(LocalHotel.QUARTO, LocalHotel.RESTAURANTE, LocalHotel.COZINHA));
        // Assunção: o enunciado não indica o fornecedor; só o armazém, onde entrega a mercadoria.
        LOCAIS_POR_PERFIL.put(Perfil.FORNECEDOR, Set.of(LocalHotel.ARMAZEM));
    }

    private PoliticaAcesso() {
    }

    /**
     * Locais a que um perfil (profissão) pode aceder por omissão, isto é, o que o script SQL grava na
     * tabela de acessos por perfil.
     *
     * @param perfil perfil do funcionário
     * @return códigos dos locais permitidos (ver as constantes de {@link LocalHotel})
     */
    public static Set<String> locaisDoPerfil(Perfil perfil) {
        return LOCAIS_POR_PERFIL.getOrDefault(Objects.requireNonNull(perfil), Set.of());
    }

    /**
     * A tabela de acessos por perfil por omissão (a mesma que o script SQL grava em
     * {@code dbo.AcessoPerfil}). Devolve uma cópia que se pode alterar.
     *
     * @return os códigos dos locais permitidos a cada perfil
     */
    public static Map<Perfil, Set<String>> acessosPorOmissao() {
        Map<Perfil, Set<String>> copia = new EnumMap<>(Perfil.class);
        LOCAIS_POR_PERFIL.forEach((perfil, locais) -> copia.put(perfil, new HashSet<>(locais)));
        return copia;
    }

    /**
     * Resultado de um pedido de acesso.
     *
     * @param permitido {@code true} se o acesso é permitido
     * @param motivo    razão da recusa, para mostrar ao utilizador (vazia se permitido)
     */
    public record Decisao(boolean permitido, String motivo) {

        /** @return decisão a permitir o acesso */
        public static Decisao permitir() {
            return new Decisao(true, "");
        }

        /**
         * @param motivo razão da recusa
         * @return decisão a recusar o acesso
         */
        public static Decisao recusar(String motivo) {
            return new Decisao(false, motivo);
        }
    }

    /**
     * Cartão mestre sem dono: acede a todos os locais, desde que esteja ativo. (Os cartões mestre dos
     * gestores têm dono e passam por {@link #paraFuncionario}, que também confirma que o gestor está ativo.)
     *
     * @param cartao cartão picado
     * @param local  local pedido
     * @return a decisão
     */
    public static Decisao paraMestre(CartaoMagnetico cartao, LocalHotel local) {
        Objects.requireNonNull(cartao, "O cartão é obrigatório.");
        Objects.requireNonNull(local, "O local é obrigatório.");
        if (!cartao.isMestre()) {
            return Decisao.recusar("O cartão não é um cartão mestre.");
        }
        if (!cartao.isAtivo()) {
            return Decisao.recusar("O cartão está desativado.");
        }
        return Decisao.permitir();
    }

    /**
     * Cartão de funcionário, com os acessos por omissão do perfil ({@link #locaisDoPerfil(Perfil)}).
     *
     * @param cartao      cartão picado
     * @param funcionario dono do cartão
     * @param local       local pedido
     * @param quarto      quarto escolhido (obrigatório se o local for o {@link LocalHotel#QUARTO}, senão pode ser nulo)
     * @return a decisão
     */
    public static Decisao paraFuncionario(CartaoMagnetico cartao, Utilizador funcionario, LocalHotel local, Quarto quarto) {
        Objects.requireNonNull(funcionario, "O funcionário é obrigatório.");
        return paraFuncionario(cartao, funcionario, local, quarto, locaisDoPerfil(funcionario.getPerfil()));
    }

    /**
     * Cartão de funcionário: os locais permitidos dependem da profissão (perfil) do dono do cartão e
     * vêm da tabela de acessos por perfil. O gestor acede sempre a todos os locais, para nunca ficar
     * sem acesso por engano na tabela.
     *
     * @param cartao          cartão picado
     * @param funcionario     dono do cartão
     * @param local           local pedido
     * @param quarto          quarto escolhido (obrigatório se o local for o {@link LocalHotel#QUARTO}, senão pode ser nulo)
     * @param locaisDoPerfil  códigos dos locais que a tabela de acessos dá ao perfil do funcionário
     * @return a decisão
     */
    public static Decisao paraFuncionario(CartaoMagnetico cartao, Utilizador funcionario, LocalHotel local,
                                          Quarto quarto, Set<String> locaisDoPerfil) {
        Objects.requireNonNull(cartao, "O cartão é obrigatório.");
        Objects.requireNonNull(funcionario, "O funcionário é obrigatório.");
        Objects.requireNonNull(local, "O local é obrigatório.");
        Objects.requireNonNull(locaisDoPerfil, "Os acessos do perfil são obrigatórios.");
        if (!cartao.isAtivo()) {
            return Decisao.recusar("O cartão está desativado.");
        }
        if (!funcionario.isAtivo()) {
            return Decisao.recusar("A conta do funcionário está desativada.");
        }
        if (local.isQuarto() && quarto == null) {
            return Decisao.recusar("Indique o número do quarto.");
        }
        Perfil perfil = funcionario.getPerfil();
        return perfil == Perfil.GESTOR || locaisDoPerfil.contains(local.getCodigo())
                ? Decisao.permitir()
                : Decisao.recusar("O perfil " + perfil.getNome() + " não tem acesso a este local ("
                                  + local.getNome() + ").");
    }

    /**
     * Cartão de cliente: precisa de uma reserva com check-in feito com este cartão.
     *
     * @param cartao  cartão picado
     * @param reserva reserva a que o cartão foi entregue no check-in (pode ser nula se não houver)
     * @param local   local pedido
     * @param quarto  quarto escolhido (obrigatório se o local for o {@link LocalHotel#QUARTO}, senão pode ser nulo)
     * @return a decisão
     */
    public static Decisao paraCliente(CartaoMagnetico cartao, Reserva reserva, LocalHotel local, Quarto quarto) {
        Objects.requireNonNull(cartao, "O cartão é obrigatório.");
        Objects.requireNonNull(local, "O local é obrigatório.");
        if (!cartao.isAtivo()) {
            return Decisao.recusar("O cartão está desativado.");
        }
        if (reserva == null || reserva.getEstado() != EstadoReserva.CHECK_IN) {
            return Decisao.recusar("O cartão não tem uma reserva com check-in ativo.");
        }
        if (local.isQuarto()) {
            return quarto != null && quarto.getNumero() == reserva.getQuarto().getNumero()
                    ? Decisao.permitir()
                    : Decisao.recusar("O cartão só permite entrar no quarto da reserva.");
        }
        if (LocalHotel.COZINHA.equals(local.getCodigo())) {
            return Decisao.recusar("Um cartão de cliente não permite acesso à cozinha.");
        }
        if (local.isExigeServico()) {
            // O serviço comprado é que dá o acesso, qualquer que seja o piso do local.
            return servicoIncluido(reserva, local)
                    ? Decisao.permitir()
                    : Decisao.recusar("Este local não está incluído nos serviços da reserva.");
        }
        if (!cartao.temAcessoAoPiso(local.getPiso())) {
            return Decisao.recusar("Um cartão de cliente não dá acesso a este local.");
        }
        return Decisao.permitir();
    }

    /**
     * Um local que exige serviço só abre se algum serviço da reserva estiver ligado a ele. Um serviço ligado a um
     * local ({@link Servico#getLocal()}) só abre esse local. Nos serviços antigos, sem local ligado, vale o que
     * sempre valeu: o nome do serviço conter o código do local (ex.: "Jantar no restaurante").
     */
    private static boolean servicoIncluido(Reserva reserva, LocalHotel local) {
        for (ConsumoServico consumo : reserva.getConsumos()) {
            Servico servico = consumo.getServico();
            if (servico.temLocal()) {
                if (servico.getLocal().getCodigo().equals(local.getCodigo())) {
                    return true;
                }
                continue;
            }
            String nome = servico.getNome();
            if (nome != null && nome.toUpperCase(Locale.ROOT).contains(local.getCodigo())) {
                return true;
            }
        }
        return false;
    }
}
