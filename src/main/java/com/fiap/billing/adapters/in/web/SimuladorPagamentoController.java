package com.fiap.billing.adapters.in.web;

import com.fiap.billing.adapters.out.pagamento.GatewayPagamentoSimulado;
import com.fiap.billing.application.dto.OrcamentoResponseDTO;
import com.fiap.billing.application.dto.SolicitanteDTO;
import com.fiap.billing.application.ports.in.OrcamentoUseCase;
import com.fiap.billing.application.ports.in.ProcessarNotificacaoPagamentoUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

/** Só no modo simulado (dev local): faz o papel do comprador e do webhook do Mercado Pago. */
@RestController
@ConditionalOnProperty(name = "app.mercadopago.modo", havingValue = "simulado")
@Tag(name = "Simulador de pagamento", description = "Somente desenvolvimento local, sem credenciais do Mercado Pago")
public class SimuladorPagamentoController {

    private final GatewayPagamentoSimulado gateway;
    private final OrcamentoUseCase orcamentoUseCase;
    private final ProcessarNotificacaoPagamentoUseCase processarNotificacao;

    public SimuladorPagamentoController(GatewayPagamentoSimulado gateway, OrcamentoUseCase orcamentoUseCase,
                                        ProcessarNotificacaoPagamentoUseCase processarNotificacao) {
        this.gateway = gateway;
        this.orcamentoUseCase = orcamentoUseCase;
        this.processarNotificacao = processarNotificacao;
    }

    @PostMapping("/api/v1/pagamentos/simulador")
    @Operation(summary = "Simular o pagamento de um orçamento aprovado")
    public Map<String, Object> pagar(@RequestParam UUID orcamentoId,
                                     @RequestParam(defaultValue = "true") boolean aprovado) {
        OrcamentoResponseDTO orcamento = orcamentoUseCase.buscar(orcamentoId, new SolicitanteDTO(null, true));
        String pagamentoId = gateway.simular(orcamentoId, orcamento.valorTotal(), aprovado);
        processarNotificacao.processar(pagamentoId);
        return Map.of("pagamentoId", pagamentoId, "aprovado", aprovado);
    }
}
