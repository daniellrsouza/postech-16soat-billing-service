package com.fiap.billing.adapters.out.pagamento;

import com.fiap.billing.application.ports.out.GatewayPagamentoPort.SituacaoPagamento;
import com.fiap.billing.domain.model.Orcamento;
import com.fiap.billing.domain.model.TipoOrcamento;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GatewayPagamentoSimulado")
class GatewayPagamentoSimuladoTest {

    private final GatewayPagamentoSimulado gateway = new GatewayPagamentoSimulado();

    @Test
    @DisplayName("cobrança aponta para o simulador e pagamentos ficam consultáveis")
    void simula() {
        Orcamento o = Orcamento.gerar(1L, null, null, TipoOrcamento.INICIAL, null, null, null, List.of());
        assertThat(gateway.criarCobranca(o).linkPagamento()).contains(o.getId().toString());

        String aprovado = gateway.simular(o.getId(), BigDecimal.TEN, true);
        String recusado = gateway.simular(o.getId(), BigDecimal.TEN, false);
        assertThat(gateway.consultarPagamento(aprovado).situacao()).isEqualTo(SituacaoPagamento.APROVADO);
        assertThat(gateway.consultarPagamento(recusado).situacao()).isEqualTo(SituacaoPagamento.RECUSADO);
        assertThat(gateway.consultarPagamento("x").situacao()).isEqualTo(SituacaoPagamento.PENDENTE);
        gateway.estornar(aprovado);
        assertThat(new MercadoPagoProperties("SIMULADO", null, null, null, null, null).simulado()).isTrue();
        assertThat(UUID.fromString(gateway.consultarPagamento(aprovado).referenciaExterna())).isEqualTo(o.getId());
    }
}
