package com.fiap.billing.application.dto;

/** Tipos de mensagem da saga que o billing consome (comandos) e publica (eventos). */
public final class TiposMensagem {

    public static final String GERAR_ORCAMENTO = "GerarOrcamento";
    public static final String CANCELAR_ORCAMENTO = "CancelarOrcamento";
    public static final String ESTORNAR_PAGAMENTOS = "EstornarPagamentos";

    public static final String ORCAMENTO_GERADO = "OrcamentoGerado";
    public static final String ORCAMENTO_APROVADO = "OrcamentoAprovado";
    public static final String ORCAMENTO_RECUSADO = "OrcamentoRecusado";
    public static final String PAGAMENTO_CONFIRMADO = "PagamentoConfirmado";
    public static final String PAGAMENTO_RECUSADO = "PagamentoRecusado";
    public static final String PAGAMENTOS_ESTORNADOS = "PagamentosEstornados";
    public static final String ORCAMENTO_CANCELADO = "OrcamentoCancelado";

    private TiposMensagem() {
    }
}
