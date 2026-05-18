**Project Testing Results**  
**Environment**  
- Backend: Spring Boot  
- Database: PostgreSQL  
- Message Queue: RabbitMQ  
- Cache: Redis  
- Base URL: http://localhost:8080  
![](data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAnEAAAACCAYAAAA3pIp+AAAABmJLR0QA/wD/AP+gvaeTAAAACXBIWXMAAA7EAAAOxAGVKw4bAAAANklEQVR4nO3OMQ2AABAAsSNBCkLfFR7wwIgHRiywEZJWQZeZ2ao9AAD+4lyruzq+ngAA8Nr1AOIEBeX8aGZPAAAAAElFTkSuQmCC)  
**Requirement 1 - Data Integrity & Concurrent Access**  
Tested endpoints:  
- GET /api/demo/stock  
- GET /api/demo/race-condition  
- POST /api/orders  
- POST /api/cart/add  
- POST /api/orders/checkout/{cartId}?usePessimisticLock=true  
Result:  
   
 The stock was checked before and after concurrent access.  
   
 The race-condition test was executed.  
   
 The final stock did not become negative.  
   
 Invalid orders with quantity greater than stock were rejected.  
   
 Checkout was tested with pessimistic locking enabled.  
Evidence:  
   
 screenshots  
![](data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAnEAAAACCAYAAAA3pIp+AAAABmJLR0QA/wD/AP+gvaeTAAAACXBIWXMAAA7EAAAOxAGVKw4bAAAANUlEQVR4nO3OMQ2AABAAsSNhwgJOUPcjIpnRgQU2QtIq6DIze3UGAMBf3Gu1VcfXEwAAXrseaJEEL8XMiYMAAAAASUVORK5CYII=)  
**Requirement 2 - Resource Management & Capacity Control**  
Tested endpoints:  
- GET /api/resource-demo/status  
- GET /api/resource-demo/rate-limit-test  
- GET /actuator/health  
- GET /actuator/metrics  
Result:  
   
 The system exposes resource monitoring information.  
   
 The health endpoint returned UP.  
   
 The rate-limit endpoint rejected requests after the allowed number of calls.  
   
 Application logs showed resource monitoring and AOP performance logs.  
Note:  
   
 The rejected rate-limit response may appear as HTTP 500 instead of HTTP 429 because the current implementation throws RuntimeException without a global exception handler.  
Evidence:  
   
 screenshots  
![](data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAnEAAAACCAYAAAA3pIp+AAAABmJLR0QA/wD/AP+gvaeTAAAACXBIWXMAAA7EAAAOxAGVKw4bAAAANUlEQVR4nO3OQQmAABRAsSeYxKS/kJkED6bwYAVvImwJtszMVu0BAPAXx1rd1fn1BACA164HHDwF+DpPyKwAAAAASUVORK5CYII=)  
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
http://localhost:8080**Requirement 4 - Batch Processing**  
Tested endpoints:  
- POST /api/batch-demo/sales-report  
- POST /api/batch-demo/restock  
- POST /api/batch-demo/cleanup  
- GET /api/batch-demo/jobs  
- GET /api/batch-demo/status  
Result:  
   
 Batch jobs were started through REST endpoints.  
   
 The jobs continued asynchronously in the background.  
   
 The job status was verified using the jobs endpoint.  
   
 The restock batch updated product stock.  
   
 The cleanup job was tested as a simulation.  
Note:  
   
 Cleanup is simulated and does not actually delete old records.  
Evidence:  
   
 screenshots  
![](data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAnEAAAACCAYAAAA3pIp+AAAABmJLR0QA/wD/AP+gvaeTAAAACXBIWXMAAA7EAAAOxAGVKw4bAAAALUlEQVR4nO3OQQ0AIAwEsAMlSJ0UrOFkGngRklZBR1WtJDsAAPzizNcDAADuNcKwAyU+nb+5AAAAAElFTkSuQmCC)  
**Requirement 5 - Load Distribution Simulation**  
Tested endpoints:  
- GET /api/resource-demo/load-balancer/nodes  
- GET /api/resource-demo/load-balancer/distribute  
- GET /api/resource-demo/load-balancer/weighted  
Result:  
   
 The system exposed three virtual nodes.  
   
 Round-robin distribution assigned tasks sequentially across nodes.  
   
 Weighted distribution assigned more tasks to higher-weight nodes.  
Note:  
   
 This is a simulation of load distribution.  
   
 It does not forward real HTTP requests to multiple running server instances.  
Evidence:  
   
 screenshots  
