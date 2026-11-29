package com.hotel4you.hotel4you.DAO;

/**
 * Não foi possível abrir uma ligação à base de dados (sem rede, servidor em baixo, rede demasiado lenta).
 * <p>
 * Como a ligação nem chegou a abrir, nada foi lido nem gravado: a operação pode ser repetida sem
 * perigo, mesmo que fosse uma gravação (S7-05).
 */
public class LigacaoIndisponivelException extends DAOException {

    private static final long serialVersionUID = 1L;

    /**
     * @param mensagem descrição do erro, pronta a mostrar ao utilizador
     * @param causa    erro original do driver
     */
    public LigacaoIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
