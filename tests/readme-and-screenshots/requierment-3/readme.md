## Requirement 3: Asynchronous Queues - RabbitMQ

This requirement demonstrates asynchronous processing using RabbitMQ.

The main idea is that the user should not wait for all background operations during order creation. When an order is created, the application sends an order event to RabbitMQ. Then a background listener consumes this event and processes extra tasks such as invoice generation and audit logging.

---

### How It Works

When a new order is created:

1. The user sends a request to create an order.
2. The order is saved in the database.
3. The application publishes the created `orderId` to RabbitMQ.
4. RabbitMQ routes the message to `order.queue`.
5. A background listener consumes the message.
6. The listener tries to generate an invoice and create audit logs.

RabbitMQ configuration used in this project:

| Component | Name |
|---|---|
| Exchange | `order.exchange` |
| Routing Key | `order.created` |
| Main Queue | `order.queue` |
| Dead Letter Queue | `order.dlq` |

Related classes:

- `RabbitMQConfig`
- `OrderService`
- `AsyncInvoiceService`
- `AuditLogService`
- `DeadLetterQueueService`

---

### How to Test This Requirement

Before testing, make sure the following services are running:

- The Spring Boot application
- PostgreSQL database
- RabbitMQ server
- Redis server, if cache is enabled in the configuration

The application should be running on:

```text
http://localhost:8080
