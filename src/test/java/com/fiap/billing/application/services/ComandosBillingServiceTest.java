package com.fiap.billing.application.services;

import com.fiap.billing.application.dto.MensagemSaga;
import com.fiap.billing.application.ports.out.EventoSagaPublisherPort;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort;
import com.fiap.billing.application.ports.out.MensagensProcessadasPort;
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
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.fiap.billing.application.dto.TiposMensagem.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("ComandosBillingService")
class ComandosBillingServiceTest {

    @Mock private OrcamentoRepositoryPort orcamentos;
    @Mock private PagamentoRepositoryPort pagamentos;
    @Mock private MensagensProcessadasPort mensagens;
    @Mock private EventoSagaPublisherPort publisher;
    @Mock private GatewayPagamentoPort gateway;

    private ComandosBillingService service;
    private final UUID sagaId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ComandosBillingService(orcamentos, pagamentos, mensagens, publisher, gateway);
        when(mensagens.registrarSeNova(any())).thenReturn(true);
        when(orcamentos.salvar(any())).thenAnswer(i -> i.getArgument(0));
        when(pagamentos.salvar(any())).thenAnswer(i -> i.getArgument(0));
    }

    private MensagemSaga comando(String tipo, Map<String, Object> dados) {
        return new MensagemSaga(UUID.randomUUID().toString(), tipo, sagaId, 7L, "corr", Instant.now(), dados);
    }

    private MensagemSaga eventoPublicado() {
        ArgumentCaptor<MensagemSaga> captor = ArgumentCaptor.forClass(MensagemSaga.class);
        verify(publisher).publicar(captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("GerarOrcamento cria o orçamento e publica OrcamentoGerado com o total")
    void gerar() {
        String clienteId = UUID.randomUUID().toString();
        service.processar(comando(GERAR_ORCAMENTO, Map.of("tipo", "ADICIONAL", "clienteId", clienteId,
                "emailCliente", "a@b.com", "itens", List.of(
                        Map.of("tipo", "SERVICO", "itemId", "s1", "descricao", "Alinhamento", "quantidade", 1, "precoUnitario", 80),
                        Map.of("tipo", "PECA", "itemId", "p1", "descricao", "Pneu", "quantidade", "2", "precoUnitario", "300.00"),
                        Map.of("tipo", "PECA", "precoUnitario", 10)))));

        ArgumentCaptor<Orcamento> captor = ArgumentCaptor.forClass(Orcamento.class);
        verify(orcamentos).salvar(captor.capture());
        Orcamento o = captor.getValue();
        assertThat(o.getTipo()).isEqualTo(TipoOrcamento.ADICIONAL);
        assertThat(o.getClienteId()).hasToString(clienteId);
        assertThat(o.getItens()).hasSize(3);
        assertThat(o.getValorTotal()).isEqualByComparingTo("690");

        MensagemSaga evento = eventoPublicado();
        assertThat(evento.tipo()).isEqualTo(ORCAMENTO_GERADO);
        assertThat(evento.sagaId()).isEqualTo(sagaId);
        assertThat(evento.correlationId()).isEqualTo("corr");
        assertThat(evento.dados()).containsEntry("tipo", "ADICIONAL").containsEntry("orcamentoId", o.getId().toString());
    }

    @Test
    @DisplayName("GerarOrcamento sem cliente nem tipo vira INICIAL")
    void gerarMinimo() {
        service.processar(comando(GERAR_ORCAMENTO, null));
        assertThat(eventoPublicado().dados()).containsEntry("tipo", "INICIAL");
    }

    @Test
    @DisplayName("CancelarOrcamento cancela só os abertos")
    void cancelar() {
        Orcamento pendente = Orcamento.gerar(7L, sagaId, null, TipoOrcamento.INICIAL, null, null, null, List.of());
        Orcamento recusado = Orcamento.gerar(7L, sagaId, null, TipoOrcamento.INICIAL, null, null, null, List.of());
        recusado.recusar("x");
        when(orcamentos.listarPorOs(7L)).thenReturn(List.of(pendente, recusado));

        service.processar(comando(CANCELAR_ORCAMENTO, Map.of("motivo", "pagamento recusado")));

        assertThat(pendente.getStatus()).isEqualTo(StatusOrcamento.CANCELADO);
        assertThat(recusado.getStatus()).isEqualTo(StatusOrcamento.RECUSADO);
        verify(orcamentos, times(1)).salvar(any());
        assertThat(eventoPublicado().tipo()).isEqualTo(ORCAMENTO_CANCELADO);
    }

    @Test
    @DisplayName("EstornarPagamentos devolve os aprovados no gateway e soma o valor")
    void estornar() {
        Orcamento pago = Orcamento.gerar(7L, sagaId, null, TipoOrcamento.INICIAL, null, null, null, List.of());
        pago.aprovar("p", "l");
        pago.registrarPagamento();
        Orcamento aberto = Orcamento.gerar(7L, sagaId, null, TipoOrcamento.ADICIONAL, null, null, null, List.of());
        Orcamento recusado = Orcamento.gerar(7L, sagaId, null, TipoOrcamento.ADICIONAL, null, null, null, List.of());
        recusado.recusar(null);
        Pagamento aprovado = Pagamento.registrar(pago, "mp-1", new BigDecimal("200.00"), StatusPagamento.APROVADO, null);
        Pagamento negado = Pagamento.registrar(pago, "mp-2", new BigDecimal("50.00"), StatusPagamento.RECUSADO, null);
        when(pagamentos.listarPagamentosDaOs(7L)).thenReturn(List.of(aprovado, negado));
        when(orcamentos.listarPorOs(7L)).thenReturn(List.of(pago, aberto, recusado));

        service.processar(comando(ESTORNAR_PAGAMENTOS, Map.of("motivo", "falha")));

        verify(gateway).estornar("mp-1");
        verify(gateway, never()).estornar("mp-2");
        assertThat(aprovado.getStatus()).isEqualTo(StatusPagamento.ESTORNADO);
        assertThat(pago.getStatus()).isEqualTo(StatusOrcamento.ESTORNADO);
        assertThat(aberto.getStatus()).isEqualTo(StatusOrcamento.CANCELADO);
        assertThat(recusado.getStatus()).isEqualTo(StatusOrcamento.RECUSADO);
        MensagemSaga evento = eventoPublicado();
        assertThat(evento.tipo()).isEqualTo(PAGAMENTOS_ESTORNADOS);
        assertThat((BigDecimal) evento.dados().get("valor")).isEqualByComparingTo("200.00");
    }

    @Test
    @DisplayName("comando repetido não faz nada")
    void repetido() {
        when(mensagens.registrarSeNova(any())).thenReturn(false);
        service.processar(comando(GERAR_ORCAMENTO, Map.of()));
        verifyNoInteractions(orcamentos, publisher);
    }

    @Test
    @DisplayName("comando desconhecido é ignorado")
    void desconhecido() {
        service.processar(comando("Outro", Map.of()));
        verifyNoInteractions(orcamentos, publisher);
    }

    @Test
    @DisplayName("MensagemSaga converte decimais e texto")
    void mensagem() {
        assertThat(MensagemSaga.decimal(null)).isEqualByComparingTo("0");
        assertThat(MensagemSaga.decimal(new BigDecimal("2.5"))).isEqualByComparingTo("2.5");
        assertThat(MensagemSaga.decimal("3")).isEqualByComparingTo("3");
        MensagemSaga m = new MensagemSaga("1", "T", null, 1L, null, null, null);
        assertThat(m.dados()).isEmpty();
        assertThat(m.texto("x")).isNull();
        assertThat(m.itens()).isEmpty();
        assertThat(MensagemSaga.evento("T", null, 1L, null, null).dados()).isEmpty();
    }
}
