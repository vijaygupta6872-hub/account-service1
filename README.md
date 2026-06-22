# Account Service

Account Service is the internal account-state service for the Event Ledger system. It stores account transactions in its own in-memory H2 database, applies idempotent transaction requests, calculates balances, and exposes account details for the Event Gateway API.

The service runs on port `8081`.

## API Endpoints

| Method | Endpoint | Description |
| --- | --- | --- |
| `POST` | `/accounts/{accountId}/transactions` | Apply a credit or debit transaction |
| `GET` | `/accounts/{accountId}/balance` | Get current account balance |
| `GET` | `/accounts/{accountId}` | Get account details and recent transactions |
| `GET` | `/health` | Service and database health check |
| `GET` | `/metrics` | Custom account-service metrics |

## Run Locally

Prerequisites:

- Java 21
- Maven wrapper included in this repository

Start the service:

```powershell
.\mvnw.cmd spring-boot:run
```

The service starts at:

```text
http://localhost:8081
```

## Run Tests

```powershell
.\mvnw.cmd test
```

## Example Requests

Apply a credit transaction:

```powershell
curl -i -X POST http://localhost:8081/accounts/acct-123/transactions `
  -H "Content-Type: application/json" `
  -H "X-Trace-Id: trace-demo-001" `
  -d '{
    "eventId": "evt-001",
    "type": "CREDIT",
    "amount": 150.00,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T14:02:11Z",
    "metadata": {
      "source": "mainframe-batch",
      "batchId": "B-9042"
    }
  }'
```

Apply a debit transaction:

```powershell
curl -i -X POST http://localhost:8081/accounts/acct-123/transactions `
  -H "Content-Type: application/json" `
  -d '{
    "eventId": "evt-002",
    "type": "DEBIT",
    "amount": 25.50,
    "currency": "USD",
    "eventTimestamp": "2026-05-15T14:05:11Z"
  }'
```

Get balance:

```powershell
curl -i http://localhost:8081/accounts/acct-123/balance
```

Get account details:

```powershell
curl -i http://localhost:8081/accounts/acct-123
```

Health check:

```powershell
curl -i http://localhost:8081/health
```

Metrics:

```powershell
curl -i http://localhost:8081/metrics
```

## Idempotency

`eventId` is unique in the Account Service database. If the same `eventId` is submitted again, the service returns the existing transaction with status `DUPLICATE` and does not create a second row or alter the account balance.

New transactions return `201 Created` with status `APPLIED`. Duplicate transactions return `200 OK` with status `DUPLICATE`.

## Balance Calculation

Balances are calculated from stored transactions:

```text
balance = total CREDIT amount - total DEBIT amount
```

Money values use `BigDecimal`.

## Trace ID Behavior

The service supports trace propagation with the `X-Trace-Id` HTTP header.

- If `X-Trace-Id` is provided, the service uses it.
- If it is missing, the service generates a UUID.
- The trace ID is added to the response as `X-Trace-Id`.
- The trace ID is stored in MDC as `traceId`.
- Structured JSON-style logs include `traceId`, timestamp, level, service name, logger, and message.

## Health

`GET /health` checks service status and H2 database connectivity.

Example response:

```json
{
  "status": "UP",
  "service": "account-service",
  "database": "UP",
  "timestamp": "2026-06-21T22:00:00Z"
}
```

## Metrics

`GET /metrics` returns custom service metrics.

Example response:

```json
{
  "service": "account-service",
  "totalTransactionCount": 3,
  "creditTransactionCount": 2,
  "debitTransactionCount": 1,
  "uniqueAccountCount": 2
}
```

## H2 Database

The service uses an in-memory H2 database.

Configuration is in `src/main/resources/application.properties`:

```properties
spring.datasource.url=jdbc:h2:mem:testdb
spring.datasource.username=sa
spring.datasource.password=
spring.h2.console.enabled=true
spring.h2.console.path=/h2-console
```

H2 console:

```text
http://localhost:8081/h2-console
```

Use JDBC URL:

```text
jdbc:h2:mem:testdb
```
