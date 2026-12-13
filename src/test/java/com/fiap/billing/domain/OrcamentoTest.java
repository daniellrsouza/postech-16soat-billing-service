package com.fiap.billing.domain;

import com.fiap.billing.domain.exceptions.OrcamentoStatusException;
import com.fiap.billing.domain.model.ItemOrcamento;
import com.fiap.billing.domain.model.Orcamento;
import com.fiap.billing.domain.model.Pagamento;
import com.fiap.billing.domain.model.StatusOrcamento;
import com.fiap.billing.domain.model.StatusPagamento;
import com.fiap.billing.domain.model.TipoItem;
import com.fiap.billing.domain.model.TipoOrcamento;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Domínio do billing")
class OrcamentoTest {

    private final UUID clienteId = UUID.randomUUID();

    private Orcamento novo() {
        return Orcamento.gerar(10L, UUID.randomUUID(), "c", TipoOrcamento.INICIAL, clienteId, "ana@email.com", "Ana",
                List.of(new ItemOrcamento(TipoItem.SERVICO, "s1", "Troca de óleo", 1, new BigDecimal("100.00")),
                        new ItemOrcamento(TipoItem.PECA, "p1", "Filtro", 2, new BigDecimal("25.50"))));
    }

    @Test
    @DisplayName("gera pendente com total somando os itens")
    void gera() {
        Orcamento o = novo();
        assertThat(o.getStatus()).isEqualTo(StatusOrcamento.PENDENTE);
        assertThat(o.getValorTotal()).isEqualByComparingTo("151.00");
        assertThat(o.isEmAberto()).isTrue();
    }

    @Test
    @DisplayName("sem itens e sem tipo vira INICIAL de valor zero")
    void semItens() {
        Orcamento o = Orcamento.gerar(1L, null, null, null, null, null, null, null);
        assertThat(o.getTipo()).isEqualTo(TipoOrcamento.INICIAL);
        assertThat(o.getValorTotal()).isEqualByComparingTo("0");
    }

    @Nested
    @DisplayName("Transições")
    class Transicoes {

        @Test
        @DisplayName("aprovar, pagar e estornar")
        void caminhoFeliz() {
            Orcamento o = novo();
            o.aprovar("pref", "https://link");
            assertThat(o.getStatus()).isEqualTo(StatusOrcamento.APROVADO);
            assertThat(o.getLinkPagamento()).isEqualTo("https://link");
            o.registrarPagamento();
            assertThat(o.getStatus()).isEqualTo(StatusOrcamento.PAGO);
            assertThat(o.cancelar("x")).isFalse();
            o.registrarEstorno("falha no reparo");
            assertThat(o.getStatus()).isEqualTo(StatusOrcamento.ESTORNADO);
            assertThat(o.getMotivo()).isEqualTo("falha no reparo");
        }

        @Test
        @DisplayName("recusar guarda o motivo")
        void recusar() {
            Orcamento o = novo();
            o.recusar("caro");
            assertThat(o.getStatus()).isEqualTo(StatusOrcamento.RECUSADO);
            assertThat(o.getMotivo()).isEqualTo("caro");
            assertThatThrownBy(() -> o.aprovar("p", "l")).isInstanceOf(OrcamentoStatusException.class);
        }

        @Test
        @DisplayName("pagamento recusado")
        void pagamentoRecusado() {
            Orcamento o = novo();
            o.aprovar("p", "l");
            o.registrarPagamentoRecusado("cartão");
            assertThat(o.getStatus()).isEqualTo(StatusOrcamento.PAGAMENTO_RECUSADO);
        }

        @Test
        @DisplayName("cancelar só em aberto")
        void cancelar() {
            Orcamento o = novo();
            assertThat(o.cancelar("compensação")).isTrue();
            assertThat(o.getStatus()).isEqualTo(StatusOrcamento.CANCELADO);
            assertThat(o.cancelar("de novo")).isFalse();
        }

        @Test
        @DisplayName("não paga sem aprovar nem estorna sem pagar")
        void invalidas() {
            Orcamento o = novo();
            assertThatThrownBy(o::registrarPagamento).isInstanceOf(OrcamentoStatusException.class);
            assertThatThrownBy(() -> o.registrarPagamentoRecusado("x")).isInstanceOf(OrcamentoStatusException.class);
            assertThatThrownBy(() -> o.registrarEstorno("x")).isInstanceOf(OrcamentoStatusException.class);
        }
    }

    @Test
    @DisplayName("pertence ao cliente pelo e-mail (token do app) ou pelo id (token da Lambda)")
    void pertenceA() {
        Orcamento o = novo();
        assertThat(o.pertenceA("ANA@email.com")).isTrue();
        assertThat(o.pertenceA(clienteId.toString())).isTrue();
        assertThat(o.pertenceA("outro@email.com")).isFalse();
        assertThat(o.pertenceA(null)).isFalse();
        o.setClienteId(null);
        assertThat(o.pertenceA(clienteId.toString())).isFalse();
    }

    @Test
    @DisplayName("item valida tipo, quantidade e preço")
    void item() {
        assertThat(new ItemOrcamento(TipoItem.PECA, "p", "d", 3, new BigDecimal("2.00")).subtotal()).isEqualByComparingTo("6");
        assertThatThrownBy(() -> new ItemOrcamento(null, "p", "d", 1, BigDecimal.ONE)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ItemOrcamento(TipoItem.PECA, "p", "d", 0, BigDecimal.ONE)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ItemOrcamento(TipoItem.PECA, "p", "d", 1, new BigDecimal("-1"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ItemOrcamento(TipoItem.PECA, "p", "d", 1, null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("pagamento registra e estorna")
    void pagamento() {
        Orcamento o = novo();
        Pagamento p = Pagamento.registrar(o, "123", new BigDecimal("151.00"), StatusPagamento.APROVADO, "accredited");
        assertThat(p.getOsId()).isEqualTo(10L);
        assertThat(p.isAprovado()).isTrue();
        p.estornar();
        assertThat(p.getStatus()).isEqualTo(StatusPagamento.ESTORNADO);
        assertThat(p.isAprovado()).isFalse();
    }
}
