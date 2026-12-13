package com.fiap.billing.application.services;

import com.fiap.billing.application.dto.MensagemSaga;
import com.fiap.billing.application.ports.out.EventoSagaPublisherPort;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort.PagamentoGateway;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort.SituacaoPagamento;
import com.fiap.billing.application.ports.out.OrcamentoRepositoryPort;
import com.fiap.billing.application.ports.out.PagamentoRepositoryPort;
import com.fiap.billing.domain.model.Orcamento;
import com.fiap.billing.domain.model.Pagamento;
import com.fiap.billing.domain.model.StatusOrcamento;
import com.fiap.billing.domain.model.StatusPagamento;
import com.fiap.billing.domain.model.TipoOrcamento;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.fiap.billing.application.dto.TiposMensagem.PAGAMENTO_CONFIRMADO;
import static com.fiap.billing.application.dto.TiposMensagem.PAGAMENTO_RECUSADO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("NotificacaoPagamentoService")
class NotificacaoPagamentoServiceTest {

    @Mock private GatewayPagamentoPort gateway;
    @Mock private OrcamentoRepositoryPort orcamentos;
    @Mock private PagamentoRepositoryPort pagamentos;
    @Mock private EventoSagaPublisherPort publisher;

    private NotificacaoPagamentoService service;
    private Orcamento orcamento;

    @BeforeEach
    void setUp() {
        service = new NotificacaoPagamentoService(gateway, orcamentos, pagamentos, publisher);
        orcamento = Orcamento.gerar(5L, UUID.randomUUID(), "c", TipoOrcamento.INICIAL, null, null, null, List.of());
        orcamento.aprovar("pref", "link");
        when(orcamentos.buscarPorId(orcamento.getId())).thenReturn(Optional.of(orcamento));
        when(pagamentos.buscarPorGatewayId(any())).thenReturn(Optional.empty());
    }

    private void gatewayDevolve(SituacaoPagamento situacao, String referencia) {
        when(gateway.consultarPagamento("mp-9")).thenReturn(
                new PagamentoGateway("mp-9", situacao, new BigDecimal("120.00"), referencia, "detalhe"));
    }

    @Test
    @DisplayName("aprovado: registra, marca PAGO e publica PagamentoConfirmado")
    void aprovado() {
        gatewayDevolve(SituacaoPagamento.APROVADO, orcamento.getId().toString());

        service.processar("mp-9");

        ArgumentCaptor<Pagamento> pagamento = ArgumentCaptor.forClass(Pagamento.class);
        verify(pagamentos).salvar(pagamento.capture());
        assertThat(pagamento.getValue().getStatus()).isEqualTo(StatusPagamento.APROVADO);
        assertThat(orcamento.getStatus()).isEqualTo(StatusOrcamento.PAGO);
        ArgumentCaptor<MensagemSaga> evento = ArgumentCaptor.forClass(MensagemSaga.class);
        verify(publisher).publicar(evento.capture());
        assertThat(evento.getValue().tipo()).isEqualTo(PAGAMENTO_CONFIRMADO);
        assertThat(evento.getValue().dados()).containsEntry("pagamentoId", "mp-9");
    }

    @Test
    @DisplayName("recusado: publica PagamentoRecusado com o detalhe")
    void recusado() {
        gatewayDevolve(SituacaoPagamento.RECUSADO, orcamento.getId().toString());

        service.processar("mp-9");

        assertThat(orcamento.getStatus()).isEqualTo(StatusOrcamento.PAGAMENTO_RECUSADO);
        ArgumentCaptor<MensagemSaga> evento = ArgumentCaptor.forClass(MensagemSaga.class);
        verify(publisher).publicar(evento.capture());
        assertThat(evento.getValue().tipo()).isEqualTo(PAGAMENTO_RECUSADO);
        assertThat(evento.getValue().dados()).containsEntry("motivo", "detalhe");
    }

    @Test
    @DisplayName("recusado sem detalhe usa motivo padrão")
    void recusadoSemDetalhe() {
        when(gateway.consultarPagamento("mp-9")).thenReturn(new PagamentoGateway("mp-9", SituacaoPagamento.RECUSADO,
                BigDecimal.TEN, orcamento.getId().toString(), null));
        service.processar("mp-9");
        assertThat(orcamento.getMotivo()).isEqualTo("pagamento recusado");
    }

    @Test
    @DisplayName("notificação repetida, pendente ou sem orçamento não publica nada")
    void ignorados() {
        when(pagamentos.buscarPorGatewayId("repetido")).thenReturn(Optional.of(new Pagamento()));
        service.processar("repetido");

        gatewayDevolve(SituacaoPagamento.PENDENTE, orcamento.getId().toString());
        service.processar("mp-9");

        gatewayDevolve(SituacaoPagamento.APROVADO, "nao-e-uuid");
        service.processar("mp-9");

        gatewayDevolve(SituacaoPagamento.APROVADO, null);
        service.processar("mp-9");

        UUID desconhecido = UUID.randomUUID();
        when(orcamentos.buscarPorId(desconhecido)).thenReturn(Optional.empty());
        gatewayDevolve(SituacaoPagamento.APROVADO, desconhecido.toString());
        service.processar("mp-9");

        verifyNoInteractions(publisher);
        verify(pagamentos, never()).salvar(any());
    }

    @Test
    @DisplayName("pago depois de cancelado: estorna na hora")
    void pagoForaDeHora() {
        orcamento.cancelar("compensação");
        gatewayDevolve(SituacaoPagamento.APROVADO, orcamento.getId().toString());

        service.processar("mp-9");

        verify(gateway).estornar("mp-9");
        ArgumentCaptor<Pagamento> pagamento = ArgumentCaptor.forClass(Pagamento.class);
        verify(pagamentos).salvar(pagamento.capture());
        assertThat(pagamento.getValue().getStatus()).isEqualTo(StatusPagamento.ESTORNADO);
        verifyNoInteractions(publisher);
    }

    @Test
    @DisplayName("recusado depois de cancelado: nada a fazer")
    void recusadoForaDeHora() {
        orcamento.cancelar("compensação");
        gatewayDevolve(SituacaoPagamento.RECUSADO, orcamento.getId().toString());
        service.processar("mp-9");
        verify(gateway, never()).estornar(any());
        verifyNoInteractions(publisher);
    }
}
