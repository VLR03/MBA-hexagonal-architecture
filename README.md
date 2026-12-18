# MBA – Cancelamento de Evento com Arquitetura Hexagonal & Clean

Implementação do desafio sobre a branch `clean-arch` do repositório
[devfullcycle/MBA-hexagonal-architecture](https://github.com/devfullcycle/MBA-hexagonal-architecture),
preservando os módulos `domain`, `application` e `infrastructure`.

## Pré-requisitos

- JDK 17 (configure `JAVA_HOME` para essa versão);
- Docker e Docker Compose para executar a aplicação com MySQL;
- Acesso à internet na primeira execução do Gradle Wrapper para baixar as dependências.

## Executar a aplicação

A partir da raiz do projeto:

```bash
docker compose up -d
./gradlew :infrastructure:bootRun
```

No Windows (PowerShell), substitua o comando Gradle por:

```powershell
.\gradlew.bat :infrastructure:bootRun
```

A aplicação ficará em `http://localhost:8080`, com MySQL na porta 3306
(banco `events`, usuário e senha `root`, conforme o ambiente de desenvolvimento
original). O Hibernate mantém o schema pelo modo `update`.

## Executar os testes

```bash
./gradlew clean test
```

Windows:

```powershell
.\gradlew.bat clean test
```

A suíte usa JUnit e, nos testes de integração, o perfil `test` com H2 em memória;
não exige um container MySQL. Os relatórios ficam em
`domain/build/reports/tests/test/index.html`,
`application/build/reports/tests/test/index.html` e
`infrastructure/build/reports/tests/test/index.html`.

Para executar somente o teste do fluxo assíncrono real:

```bash
./gradlew :infrastructure:test --tests '*CancelEventUseCaseIT'
```

## Cancelamento e eventos de domínio

O `CancelEventUseCase` carrega o agregado `Event` pela porta `EventRepository`.
`Event.cancel()` altera seu estado para `CANCELLED`, impede novos cancelamentos
e reservas e registra `EventCancelled` (tipo `event.cancelled`).
O `EventDatabaseRepository` persiste o estado e o evento na outbox na mesma
transação. O `OutboxRelay` publica a mensagem pelo `QueueGateway`; o
`ConsumerQueueGateway` a recebe e despacha o `CancelEventTicketsUseCase`
assincronamente. O caso de uso consulta os ingressos do evento pela porta
`TicketRepository`, executa `Ticket.cancel()` e persiste as alterações.
Reprocessar o evento não quebra a cascata nem altera ingressos de outros eventos.
O comando de cancelamento não depende de ingressos; a consistência entre os
agregados é eventual. Conforme o enunciado, ingressos ainda em criação no
instante do cancelamento estão fora do escopo.

## REST

Utilize o ID de um evento existente (criado por meio de `POST /events`, após
criar um parceiro por meio de `POST /partners`).

| Método | Rota | Resultado |
| --- | --- | --- |
| GET | `/events/{id}` | 200: representação completa (`id`, `name`, `date`, `totalSpots`, `status`) |
| GET | `/events/{id}` com `X-Public: true` | 200: representação reduzida (`id`, `status`) |
| POST | `/events/{id}/cancel` | 200: `id`, `status: CANCELLED` |
| POST | `/events/{id}/subscribe` | 422 se o evento estiver cancelado |

Os dois presenters retornam HTTP 404 sem corpo quando o evento não existe.
Cancelar um evento inexistente ou já cancelado retorna HTTP 422 com a mensagem
`Event not found` ou `Event already cancelled`, respectivamente.
O header `X-Public` segue a convenção original do controller de clientes:
quando presente, seleciona o presenter público.

Exemplo (substitua `EVENT_ID` por um UUID existente):

```bash
curl http://localhost:8080/events/EVENT_ID
curl -H "X-Public: true" http://localhost:8080/events/EVENT_ID
curl -X POST http://localhost:8080/events/EVENT_ID/cancel
```

O cancelamento dos ingressos é assíncrono; o retorno HTTP confirma apenas a
alteração do estado do evento.

## GraphQL

Endpoint: `http://localhost:8080/graphql`.
Interface de testes: `http://localhost:8080/graphiql`.

```graphql
query GetEvent($id: ID!) {
  eventOfId(id: $id) {
    id
    name
    date
    totalSpots
    status
  }
}
```

```graphql
mutation CancelEvent($id: ID!) {
  cancelEvent(id: $id) {
    id
    status
  }
}
```

Variáveis: `{"id":"UUID_DO_EVENTO"}`.

A consulta de um evento inexistente retorna `null`. O campo `status` é
opcional no schema `Event`, preservando a compatibilidade do retorno original
de `createEvent`. A consulta e o cancelamento informam o estado atual.

## Arquitetura

- **Domain:** agregados, invariantes, estados, eventos de domínio e portas.
- **Application:** casos de uso com records Input/Output; nenhum framework.
- **Infrastructure:** adapters JPA, presenters, controllers REST, resolvers
  GraphQL, composição de beans e fluxo outbox/relay/fila.

Tanto REST quanto GraphQL dirigem os mesmos casos de uso. A representação
completa ou reduzida no REST é decidida pelos presenters, não pela aplicação.
