# billing-service

Microsserviço de **orçamento e pagamento** da oficina mecânica (Tech Challenge, Fase 4, pós FIAP
16SOAT). Participa da saga da ordem de serviço orquestrada pelo
[os-service](https://github.com/daniellrsouza/postech-16soat-os-service): gera orçamentos a partir do
diagnóstico, registra aprovação ou recusa do cliente, cobra pelo **Mercado Pago (Checkout Pro)** e
faz estorno quando a saga é compensada.

| | |
|---|---|
| Stack | Java 21 · Spring Boot 3.5 · Spring Cloud AWS 3.4 (SQS/SNS) · Arquitetura hexagonal |
| Banco | PostgreSQL (database `billing_<env>` próprio no RDS compartilhado, D5), Flyway |
| Mensageria | consome `billing-commands` (SQS), publica no tópico `billing-events` (SNS) |
| Pagamento | Mercado Pago em sandbox: preferência, webhook com assinatura `x-signature`, refund |
| Qualidade | JaCoCo com gate de **80% de linhas** no `mvn verify`, ArchUnit, SonarCloud |

## Cobertura de testes

| Métrica | Valor |
|---|---|
| Linhas | **97,9%** |
| Branches | 89,5% |
| Testes | 49 (unitários, WireMock do Mercado Pago, integração com PostgreSQL via Testcontainers, ArchUnit) |

O build falha abaixo de 80% (`jacoco:check` no `pom.xml`). O relatório fica em
`target/site/jacoco/index.html` e é publicado como artefato em cada execução do pipeline.

## Arquitetura

```
com.fiap.billing
  domain/          Orcamento (máquina de estados), ItemOrcamento, Pagamento
  application/
    ports/in       ProcessarComandoBillingUseCase, OrcamentoUseCase, ProcessarNotificacaoPagamentoUseCase
    ports/out      OrcamentoRepositoryPort, PagamentoRepositoryPort, GatewayPagamentoPort,
                   EventoSagaPublisherPort, MensagensProcessadasPort
    services       ComandosBillingService, OrcamentoService, NotificacaoPagamentoService
  adapters/
    in/messaging   BillingComandosListener (@SqsListener)
    in/web         OrcamentoController, MercadoPagoWebhookController, SimuladorPagamentoController
    out/persistence JPA + Flyway
    out/messaging  SnsEventoSagaPublisher
    out/pagamento  MercadoPagoGateway (REST) · GatewayPagamentoSimulado (dev local)
```

Estados do orçamento: `PENDENTE → APROVADO → PAGO`, com `RECUSADO`, `PAGAMENTO_RECUSADO`,
`CANCELADO` (compensação antes do pagamento) e `ESTORNADO` (compensação depois do pagamento).

### Papel na saga

| Comando recebido | Efeito | Evento publicado |
|---|---|---|
| `GerarOrcamento` (INICIAL ou ADICIONAL) | cria o orçamento com os itens do diagnóstico | `OrcamentoGerado` |
| `CancelarOrcamento` | cancela orçamentos em aberto da OS | `OrcamentoCancelado` |
| `EstornarPagamentos` | refund no Mercado Pago de tudo que foi pago na OS | `PagamentosEstornados` |

| Ação do cliente / gateway | Evento publicado |
|---|---|
| `POST /api/v1/orcamentos/{id}/aprovar` (cria a cobrança e devolve o link de pagamento) | `OrcamentoAprovado` |
| `POST /api/v1/orcamentos/{id}/recusar` | `OrcamentoRecusado` |
| Webhook do Mercado Pago com pagamento aprovado / recusado | `PagamentoConfirmado` / `PagamentoRecusado` |

Consumidores idempotentes pelo `messageId` (`mensagens_processadas`) e notificações do Mercado
Pago idempotentes pelo id do pagamento. Pagamento aprovado para orçamento que já não está
`APROVADO` (ex.: OS cancelada no meio) é estornado automaticamente. Contratos completos em
[SAGA_CONTRATOS.md](https://github.com/daniellrsouza/postech-16soat-os-service/blob/develop/docs/saga-contratos.md).

## Endpoints

Swagger UI: `http://localhost:8082/swagger-ui.html` (com o compose do os-service).

| Método | Caminho | Acesso |
|---|---|---|
| GET | `/api/v1/orcamentos/{id}` | dono (CLIENTE) ou ADMIN/FUNCIONARIO |
| GET | `/api/v1/orcamentos?osId=` | ADMIN, FUNCIONARIO |
| POST | `/api/v1/orcamentos/{id}/aprovar` | dono (CLIENTE) ou ADMIN/FUNCIONARIO |
| POST | `/api/v1/orcamentos/{id}/recusar` | dono (CLIENTE) ou ADMIN/FUNCIONARIO |
| POST | `/api/public/pagamentos/webhook` | público, validado pela assinatura `x-signature` |
| POST | `/api/v1/pagamentos/simulador?orcamentoId=&aprovado=` | só com `MERCADOPAGO_MODO=simulado` |

Autenticação: JWT HS256 com o mesmo `JWT_SECRET` do os-service e da Lambda (claim `role`).

## Executar localmente

A stack completa (3 serviços, PostgreSQL, LocalStack com filas/tópicos/tabelas) sobe pelo
`docker-compose.yml` do os-service, com este repositório clonado ao lado:

```bash
git clone https://github.com/daniellrsouza/postech-16soat-os-service
git clone https://github.com/daniellrsouza/postech-16soat-billing-service
cd postech-16soat-os-service && docker compose up --build
```

Localmente o pagamento usa `MERCADOPAGO_MODO=simulado`: o simulador dispara o mesmo fluxo do
webhook. O roteiro `infra/e2e/saga_e2e.py` do os-service exercita a saga inteira.

## Testes

```bash
./mvnw verify          # unitários + integração (Docker para o Testcontainers) + gate de 80%
```

## Variáveis de ambiente

| Variável | Padrão | Descrição |
|---|---|---|
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | `localhost:5433/billing` | banco do serviço |
| `JWT_SECRET` | valor de dev | chave HS256 compartilhada |
| `SAGA_FILA_BILLING_COMMANDS` | `billing-commands` | fila de comandos |
| `SAGA_TOPICO_BILLING_EVENTS` | `billing-events` | tópico de eventos |
| `AWS_REGION`, `AWS_ENDPOINT_URL` | `us-east-1`, vazio | `AWS_ENDPOINT_URL` só no LocalStack |
| `MERCADOPAGO_MODO` | `simulado` | `mercadopago` em homolog/prod |
| `MERCADOPAGO_ACCESS_TOKEN`, `MERCADOPAGO_WEBHOOK_SECRET` | vazio | credenciais de **teste** (GitHub Secrets) |
| `MERCADOPAGO_NOTIFICATION_URL` | vazio | URL pública do webhook (montada pelo pipeline) |

## Deploy

Pipeline em [`.github/workflows/pipeline.yml`](.github/workflows/pipeline.yml): testes com gate de
cobertura e SonarCloud em todo PR; push na `develop` publica no ECR e faz deploy em **homolog**;
push na `main`, em **prod**. Manifests em [`k8s/`](k8s/README.md) (NodePort 30082 prod / 30083
homolog). Filas, tópicos e ECR vêm do
[infra-k8s](https://github.com/daniellrsouza/postech-16soat-infra-k8s); o banco, do
[infra-db](https://github.com/daniellrsouza/postech-16soat-infra-db).

Secrets do repositório: `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `AWS_SESSION_TOKEN`,
`SONAR_TOKEN`, `NEW_RELIC_LICENSE_KEY`, `MERCADOPAGO_ACCESS_TOKEN`, `MERCADOPAGO_WEBHOOK_SECRET`.
