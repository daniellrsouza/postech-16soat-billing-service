package com.fiap.billing.adapters.in.web;

import com.fiap.billing.application.dto.OrcamentoResponseDTO;
import com.fiap.billing.application.dto.RecusarOrcamentoRequestDTO;
import com.fiap.billing.application.dto.SolicitanteDTO;
import com.fiap.billing.application.ports.in.OrcamentoUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orcamentos")
@Tag(name = "Orçamentos", description = "Consulta e resposta do cliente; aprovar gera o link de pagamento do Mercado Pago")
@SecurityRequirement(name = "bearerAuth")
public class OrcamentoController {

    private final OrcamentoUseCase orcamentoUseCase;

    public OrcamentoController(OrcamentoUseCase orcamentoUseCase) {
        this.orcamentoUseCase = orcamentoUseCase;
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar orçamento (cliente dono ou oficina)")
    public OrcamentoResponseDTO buscar(@PathVariable UUID id, Authentication auth) {
        return orcamentoUseCase.buscar(id, solicitante(auth));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FUNCIONARIO')")
    @Operation(summary = "Listar orçamentos de uma OS")
    public List<OrcamentoResponseDTO> listarPorOs(@RequestParam Long osId) {
        return orcamentoUseCase.listarPorOs(osId);
    }

    @PostMapping("/{id}/aprovar")
    @Operation(summary = "Aprovar orçamento: devolve o link de pagamento do Checkout Pro")
    public OrcamentoResponseDTO aprovar(@PathVariable UUID id, Authentication auth) {
        return orcamentoUseCase.aprovar(id, solicitante(auth));
    }

    @PostMapping("/{id}/recusar")
    @Operation(summary = "Recusar orçamento (o inicial cancela a OS; o adicional não)")
    public OrcamentoResponseDTO recusar(@PathVariable UUID id,
                                        @Valid @RequestBody(required = false) RecusarOrcamentoRequestDTO request,
                                        Authentication auth) {
        return orcamentoUseCase.recusar(id, request != null ? request.motivo() : null, solicitante(auth));
    }

    static SolicitanteDTO solicitante(Authentication auth) {
        if (auth == null) {
            return new SolicitanteDTO(null, false);
        }
        boolean oficina = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()) || "ROLE_FUNCIONARIO".equals(a.getAuthority()));
        return new SolicitanteDTO(auth.getName(), oficina);
    }
}
