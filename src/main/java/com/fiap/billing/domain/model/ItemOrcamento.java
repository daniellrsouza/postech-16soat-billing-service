package com.fiap.billing.domain.model;

import java.math.BigDecimal;

/** Linha do orçamento: serviço ou peça com o preço vindo do catálogo do execution-service. */
public record ItemOrcamento(TipoItem tipo, String itemId, String descricao, int quantidade, BigDecimal precoUnitario) {

    public ItemOrcamento {
        if (tipo == null) {
            throw new IllegalArgumentException("Tipo do item é obrigatório");
        }
        if (quantidade <= 0) {
            throw new IllegalArgumentException("Quantidade do item deve ser positiva");
        }
        if (precoUnitario == null || precoUnitario.signum() < 0) {
            throw new IllegalArgumentException("Preço do item não pode ser negativo");
        }
    }

    public BigDecimal subtotal() {
        return precoUnitario.multiply(BigDecimal.valueOf(quantidade));
    }
}
