package com.fiap.billing.application.services;

import com.fiap.billing.application.dto.MensagemSaga;
import com.fiap.billing.application.dto.OrcamentoResponseDTO;
import com.fiap.billing.application.dto.SolicitanteDTO;
import com.fiap.billing.application.exceptions.AcessoNegadoException;
import com.fiap.billing.application.exceptions.OrcamentoNaoEncontradoException;
import com.fiap.billing.application.ports.out.EventoSagaPublisherPort;
import com.fiap.billing.application.ports.out.GatewayPagamentoPort;
import com.fiap.billing.application.ports.out.OrcamentoRepositoryPort;
import com.fiap.billing.domain.exceptions.OrcamentoStatusException;
import com.fiap.billing.domain.model.Orcamento;
import com.fiap.billing.domain.model.StatusOrcamento;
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

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.fiap.billing.application.dto.TiposMensagem.ORCAMENTO_APROVADO;
import static com.fiap.billing.application.dto.TiposMensagem.ORCAMENTO_RECUSADO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("OrcamentoService")
class OrcamentoServiceTest {

    @Mock private OrcamentoRepositoryPort repository;
    @Mock private GatewayPagamentoPort gateway;
    @Mock private EventoSagaPublisherPort publisher;

    private OrcamentoService service;
    private Orcamento orcamento;
    private final SolicitanteDTO dono = new SolicitanteDTO("ana@email.com", false);

    @BeforeEach
    void setUp() {
        service = new OrcamentoService(repository, gateway, publisher);
        orcamento = Orcamento.gerar(3L, UUID.randomUUID(), "c", TipoOrcamento.INICIAL, UUID.randomUUID(),
                "ana@email.com", "Ana", List.of());
        when(repository.buscarPorId(orcamento.getId())).thenReturn(Optional.of(orcamento));
        when(repository.salvar(any())).thenAnswer(i -> i.getArgument(0));
        when(gateway.criarCobranca(any())).thenReturn(new GatewayPagamentoPort.Cobranca("pref-1", "https://mp/checkout"));
    }

    @Test
    @DisplayName("aprovar cria a cobrança, devolve o link e publica OrcamentoAprovado")
    void aprovar() {
        OrcamentoResponseDTO resposta = service.aprovar(orcamento.getId(), dono);

        assertThat(resposta.status()).isEqualTo(StatusOrcamento.APROVADO);
        assertThat(resposta.linkPagamento()).isEqualTo("https://mp/checkout");
        ArgumentCaptor<MensagemSaga> captor = ArgumentCaptor.forClass(MensagemSaga.class);
        verify(publisher).publicar(captor.capture());
        assertThat(captor.getValue().tipo()).isEqualTo(ORCAMENTO_APROVADO);
        assertThat(captor.getValue().dados()).containsEntry("tipo", "INICIAL").doesNotContainKey("motivo");
    }

    @Test
    @DisplayName("não aprova duas vezes nem chama o gateway")
    void aprovarDeNovo() {
        orcamento.recusar(null);
        assertThatThrownBy(() -> service.aprovar(orcamento.getId(), dono)).isInstanceOf(OrcamentoStatusException.class);
        verifyNoInteractions(gateway);
    }

    @Test
    @DisplayName("recusar publica OrcamentoRecusado com o motivo")
    void recusar() {
        service.recusar(orcamento.getId(), "muito caro", new SolicitanteDTO("func@oficina", true));

        ArgumentCaptor<MensagemSaga> captor = ArgumentCaptor.forClass(MensagemSaga.class);
        verify(publisher).publicar(captor.capture());
        assertThat(captor.getValue().tipo()).isEqualTo(ORCAMENTO_RECUSADO);
        assertThat(captor.getValue().dados()).containsEntry("motivo", "muito caro");
    }

    @Test
    @DisplayName("outro cliente não vê nem responde")
    void outroCliente() {
        SolicitanteDTO outro = new SolicitanteDTO("bob@email.com", false);
        assertThatThrownBy(() -> service.buscar(orcamento.getId(), outro)).isInstanceOf(AcessoNegadoException.class);
        assertThatThrownBy(() -> service.aprovar(orcamento.getId(), outro)).isInstanceOf(AcessoNegadoException.class);
    }

    @Test
    @DisplayName("buscar, listar e 404")
    void consultas() {
        assertThat(service.buscar(orcamento.getId(), dono).id()).isEqualTo(orcamento.getId());
        when(repository.listarPorOs(3L)).thenReturn(List.of(orcamento));
        assertThat(service.listarPorOs(3L)).hasSize(1);
        UUID outro = UUID.randomUUID();
        when(repository.buscarPorId(outro)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.buscar(outro, dono)).isInstanceOf(OrcamentoNaoEncontradoException.class);
    }
}
