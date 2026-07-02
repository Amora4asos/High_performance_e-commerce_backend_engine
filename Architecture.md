# مشروع مادة البرمجة المتوازية - الفصل الدراسي 2026
## High-Performance E-Commerce Backend Engine

### 1. نظرة عامة على المعمارية (Architecture Overview)

```
┌─────────────────────────────────────────────────────────────┐
│                        Client Layer                          │
│              (Web / Mobile / Postman / Swagger)              │
└─────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────┐
│                   Controller Layer (REST API)                │
│  UserController │ ProductController │ CartController │       │
│  OrderController                                              │
└─────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────┐
│                    Service Layer (Business Logic)            │
│  UserService │ ProductService │ CartService │ OrderService  │
│  AsyncInvoiceService │ BatchProcessingService │ NotificationService │
└─────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────┐
│              AOP Layer (Cross-Cutting Concerns)              │
│  PerformanceAspect │ RateLimitingAspect │ CircuitBreakerAspect │
│  LoggingAspect │ CacheEvictAspect         │
└─────────────────────────────────────────────────────────────┘
                              │
                              ▼
┌─────────────────────────────────────────────────────────────┐
│                   Repository Layer (JPA)                     │
│  UserRepository │ ProductRepository │ CartRepository │       │
│  OrderRepository │ OrderItemRepository                      │
└─────────────────────────────────────────────────────────────┘
                              │
              ┌───────────────┼───────────────┐
              ▼               ▼               ▼
        ┌─────────┐    ┌─────────┐    ┌─────────────┐
        │PostgreSQL│    │  Redis  │    │  RabbitMQ   │
        │  (JPA)  │    │ (Cache) │    │   (Async)   │
        └─────────┘    └─────────┘    └─────────────┘
```

### 2. التقنيات المستخدمة (Tech Stack)

| الطبقة | التقنية | الغرض |
|--------|---------|-------|
| Backend Framework | Spring Boot 4.0.6 | إطار العمل الأساسي |
| Database | PostgreSQL | تخزين البيانات الرئيسية |
| ORM | Spring Data JPA | التعامل مع قاعدة البيانات |
| Cache | Redis + Spring Cache | تسريع قراءة المنتجات |
| Distributed Lock | Redisson (Redis) | منع Cache Stampede + Race Condition في Cluster |
| Messaging | RabbitMQ + Spring AMQP | إشعارات غير متزامنة |
| Validation | Jakarta Validation | التحقق من صحة البيانات |
| Docs | OpenAPI (Swagger) | توثيق الـAPI |
| Monitoring | Spring Actuator + Micrometer | مراقبة الصحة والأداء |
| AOP | Spring AOP | تتبع الأداء والأحداث |
| Retry | Spring Retry (@Retryable) | إعادة المحاولة عند Race Condition |
| Rate Limiting | Custom Token Bucket AOP | تقييد الطلبات وحماية من Overload |
| Circuit Breaker | Custom AOP Aspect | حماية من الانهيار المتسلسل |
| Async Queues | RabbitMQ + @Async + @RabbitListener | نقل الفواتير والإشعارات خارج المسار الرئيسي |
| Batch Processing | @Scheduled + Pageable Chunks | معالجة البيانات الضخمة على دفعات |
| Load Balancer | Round-Robin Service | توزيع الأحمال عبر العُقد |

### 3. نقاط التزامن والتزامن الآمن (Synchronization Points & Thread-Safe Concurrency)

#### 3.1 نقاط التزامن مع قاعدة البيانات:

| النقطة | الكيان | آلية الحماية | الغرض |
|--------|--------|-------------|-------|
| S1 | Product.stockQuantity | Optimistic Locking (@Version) | منع Race Condition عند خصم المخزون |
| S2 | Product.stockQuantity | Pessimistic Locking (SELECT FOR UPDATE) | بديل لقفل تشاؤمي عند الطلب |
| S3 | User.balance | Transactional + Retry | خصم الرصيد بأمان |
| S4 | Cart.items | synchronized (CartService) | منع تعديل السلة المتزامن |
| S5 | OrderService.createOrder() | @Retryable (5x, Exponential Backoff) | إعادة محاولة تلقائية عند Race Condition |
| S6 | OrderService.checkoutFromCart() | @Retryable + Pessimistic Lock اختياري | حماية checkout من السلة |

#### 3.2 استراتيجيات التزامن المطبقة:

1. **Optimistic Locking**: يُستخدم على `Product.version` لمنع تعديلات متزامنة على المخزون. عند تضارب، يرمى `ObjectOptimisticLockingFailureException`.
2. **Pessimistic Locking**: طريقة `findByIdWithLock()` في `ProductRepository` تستخدم `LockModeType.PESSIMISTIC_WRITE` لقفل الصف أثناء قراءته.
3. **Spring Retry (@Retryable)**: عند حدوث `ObjectOptimisticLockingFailureException`، يُعاد المحاولة تلقائياً حتى 5 مرات مع Exponential Backoff (200ms → 400ms → 800ms...).
4. **@Recover**: إذا فشلت جميع المحاولات، تُنفّذ طريقة Recovery تُرجع رسالة خطأ مناسبة.
5. **Database Transactions**: جميع عمليات الخصم/الإنشاء تتم ضمن `@Transactional` لضمان ACID.
6. **synchronized**: `CartService.addToCart()` تستخدم `synchronized` لمنع تعديلات متزامنة على السلة.
7. **Cache Synchronization**: استخدام `@CacheEvict` لمسح الكاش عند تغير المخزون.

### 4. اختناقات النظام المحتملة (Bottleneck Analysis)

| الاختناق | السبب | الحل المطبق |
|----------|-------|-------------|
| B1 | قراءة متكررة لبيانات المنتجات | Redis Cache (@Cacheable) |
| B2 | شراء متزامن لنفس المنتج | Optimistic + Pessimistic Locking |
| B3 | خصم الرصيد + المخزون في آن واحد | Transactional + @Retryable (5x) + @Recover |
| B4 | إرسال إشعارات يُبطئ الرد | RabbitMQ Async Queue |
| B5 | إعادة شحن المخزون يدوياً | Scheduled Batch Job (كل 60 ثانية) |
| B6 | استهلاك مفرط للـAPI | Rate Limiting (Token Bucket) |
| B7 | انهيار خدمة خارجية | Circuit Breaker (OPEN/CLOSED/HALF_OPEN) |
| B8 | Queue ممتلئة | Thread Pool Monitoring + Backpressure |
| B9 | فقدان رسائل RabbitMQ | Dead Letter Queue (DLQ) |
| B10 | معالجة بيانات ضخمة | Chunk Processing (Pageable) |

### 5. تدفق البيانات (Data Flow)

#### 5.1 تدفق إنشاء الطلب (Order Flow):
```
User -> CartController.addItem() -> CartService (thread-safe)
User -> OrderController.checkout() -> OrderService.createOrderFromCart()
   -> User.balance check & deduct
   -> Product.stockQuantity deduct (with lock)
   -> Order + OrderItem save
   -> ProductService.clearProductCache()
   -> RabbitMQ publish (order.created)
   -> NotificationService.processOrderEvent() (async)
      -> generate invoice
      -> send email notification
```

#### 5.2 تدفق المعالجة غير المتزامنة (Async Flow - NFR3):
```
OrderService.createOrder() / checkoutFromCart()
   -> rabbitTemplate.convertAndSend("order.exchange", "order.created", orderId)
   -> [RabbitMQ Queue: order.queue]
   -> AsyncInvoiceService.processOrderEvent() (@RabbitListener + @Async)
      -> find Order by ID
      -> generateInvoice() with Tax (15%)
      -> InvoiceRepository.save()
      -> AuditLogService.logSuccess("INVOICE_GENERATED")
      -> simulate email notification
      -> AuditLogService.logSuccess("EMAIL_SENT")
   -> [On Failure] -> Dead Letter Queue (order.dlq)
      -> DeadLetterQueueService.handleDeadLetter()
      -> AuditLogService.logFailure("DLQ_MESSAGE")
```

#### 5.3 تدفق معالجة الدفعات (Batch Flow - NFR4):
```
BatchScheduler.scheduledDailySalesReport() (cron = "0 0 2 * * ?")
   -> BatchProcessingService.generateDailySalesReport(chunkSize=100)
      -> createBatchJob("DAILY_SALES_REPORT")
      -> while (hasMorePages):
         -> PageRequest.of(page, chunkSize)
         -> orderRepository.findAll(pageable)
         -> process each order in chunk
         -> update BatchJob.processedItems
         -> sleep(200ms) between chunks
      -> BatchJob.status = COMPLETED
      -> AuditLogService.logSuccess("BATCH_COMPLETED")

BatchScheduler.scheduledRestockBatch() (fixedRate=60000)
   -> BatchProcessingService.restockProductsBatch(chunkSize=50, amount=10)
      -> findAll products
      -> for chunk in products:
         -> update stock for each product
         -> BatchJob.processedItems += chunk.size
         -> sleep(100ms) between chunks
      -> BatchJob.status = COMPLETED
```

### 6. المعالجة غير المتزامنة (Asynchronous Queues - NFR3)

**RabbitMQ Setup:**
- **Exchange**: `order.exchange` (Direct)
- **Queue**: `order.queue` (مع Dead Letter 설정)
- **DLQ**: `order.dlq` (Dead Letter Queue)
- **DLX**: `order.dlx` (Dead Letter Exchange)
- **TTL**: 5 دقائق للرسائل

**Async Invoice Service:**
- `@RabbitListener(queues = "order.queue")` يستقبل أحداث الطلب
- يعمل في Thread منفصل تماماً عن طلب HTTP الأصلي
- يُنشئ `Invoice` حقيقية مع:
  - رقم فريد (INV-20260509-0001)
  - ضريبة 15%
  - محتوى الفاتورة كـ Text
  - `InvoiceStatus`: PENDING → GENERATED → SENT

**Dead Letter Queue (DLQ):**
- عند فشل الرسالة بعد عدة محاولات، تُرسل تلقائياً إلى `order.dlq`
- `DeadLetterQueueService` يستقبل الرسائل ويسجلها في Audit Log
- يضمن عدم فقدان أي بيانات

**Audit Log Service:**
- `@Async` - تسجيل الأحداث خارج المسار الرئيسي
- يتتبع: INVOICE_GENERATED, EMAIL_SENT, DLQ_MESSAGE, BATCH_COMPLETED
- يُخزن في جدول `audit_logs` مع: eventType, entityType, action, status, errorMessage

### 7. معالجة البيانات على دفعات (Batch Processing - NFR4)

**Chunk Processing:**
- تقسيم البيانات الكبيرة إلى "Chunks" (صفحات صغيرة)
- `PageRequest.of(page, chunkSize)` لتقليل استهلاك الذاكرة
- بين كل Chunk: `Thread.sleep(100-200ms)` لتخفيف الضغط على DB

**BatchJob Entity:**
- يتتبع حالة كل مهمة: PENDING → RUNNING → COMPLETED/FAILED
- `getProgressPercent()`: نسبة الإنجاز 0-100%
- `processedItems`, `failedItems`, `totalItems`
- `resultSummary`: ملخص النتائج النهائية

**المهام المجدولة:**
| المهمة | التوقيت | Chunk Size | الوصف |
|--------|---------|------------|-------|
| Daily Sales Report | 2:00 AM (cron) | 100 | حساب الإيرادات اليومية |
| Restock Products | كل 60 ثانية | 50 | إعادة شحن المخزون |
| Cleanup Old Data | Sunday 4:00 AM | 500 | حذف بيانات >90 يوم |

### 8. إدارة الموارد ومراقبتها (Resource Management & Capacity Control)

**Rate Limiting (Token Bucket Algorithm):**
- التعليق `@RateLimited` يُطبّق على Endpoints الحساسة (`createOrder`, `checkoutFromCart`)
- كل IP/Mستخدم لديه "Bucket" مستقل بسعة محددة وإعادة تعبئة دورية
- عند نفاد التوكنات: يرجع `429 Too Many Requests`

**Circuit Breaker (State Machine):**
- التعليق `@CircuitBreakerEnabled` يحمي من Cascading Failure
- الحالات: `CLOSED` → `OPEN` (بعد 5 أخطاء) → `HALF_OPEN` (بعد 30 ثانية) → `CLOSED`
- في حالة `OPEN`: الطلبات تُرفض فوراً بدون تنفيذ

**Resource Monitor:**
- `@Scheduled(fixedRate=30000)` يراقب كل 30 ثانية:
  - Heap Memory Usage
  - Thread Pool Stats (active, queue size)
  - System Load Average
- يُحذر عند Heap > 85% أو Queue ممتلئة تقريباً

**Connection Pool (HikariCP):**
- max-pool-size: 20 | min-idle: 5
- connection-timeout: 20s | idle-timeout: 5min

### 7. توزيع الأحمال (Load Distribution)

**الاستراتيجية الحالية:**
- **Round-Robin**: توزيع المهام بالتساوي على العُقد المتاحة
- **Weighted Round-Robin**: العُقد الأقوى تستقبل نسبة أكبر (3:2:1)

**في بيئة الإنتاج:**
- **Horizontal Scaling**: تشغيل multiple instances على أجهزة مختلفة
- **Reverse Proxy**: Nginx / HAProxy لتوزيع الطلبات
- **Service Discovery**: Spring Cloud Eureka + Gateway

**المكونات:**
- `LoadBalancerService`: توزيع المهام عبر Virtual Nodes
- `ResourceHealthIndicator`: فحص صحة العقد قبل التوزيع

### 10. تتبع الأداء عبر AOP (Performance Tracking)

يتم قياس زمن تنفيذ جميع الطرق في طبقة `Service` و`Controller` تلقائياً باستخدام `PerformanceAspect`.

يُسجل:
- اسم الطريقة
- زمن التنفيذ (ms)
- نوع العملية (READ / WRITE / DELETE)
- النتيجة (SUCCESS / FAILURE)

### 11. قواعد الـAPI (API Endpoints)

| Method | Endpoint | الوصف |
|--------|----------|-------|
| POST | /api/users/register | تسجيل مستخدم جديد |
| POST | /api/users/login | تسجيل دخول |
| GET | /api/products | عرض كل المنتجات |
| GET | /api/products/{id} | عرض منتج محدد (مع Cache) |
| POST | /api/cart/add | إضافة للسلة |
| GET | /api/cart/{userId} | عرض سلة المستخدم |
| DELETE | /api/cart/{cartId}/items/{itemId} | حذف عنصر من السلة |
| POST | /api/orders/checkout/{cartId} | إتمام الطلب والدفع |
| GET | /api/orders/user/{userId} | عرض طلبات المستخدم |
| GET | /api/demo/race-condition | إثبات Race Condition (Stress Test) |
| GET | /api/demo/stock | عرض المخزون الحالي |
| GET | /api/resource-demo/status | حالة موارد النظام (Memory, Threads, Load) |
| GET | /api/resource-demo/rate-limit-test | اختبار Rate Limiting (5 req/min) |
| GET | /api/resource-demo/load-balancer/nodes | عرض العقد المتاحة |
| GET | /api/resource-demo/load-balancer/distribute | توزيع مهمة (Round-Robin) |
| GET | /api/resource-demo/load-balancer/weighted | توزيع مهمة (Weighted) |
| GET | /api/async-demo/status | حالة المعالجة غير المتزامنة |
| GET | /api/async-demo/invoices/order/{orderId} | عرض الفاتورة لطلب |
| GET | /api/async-demo/audit-logs | آخر سجلات التدقيق |
| GET | /api/async-demo/audit-logs/{eventType} | سجلات حدث معين |
| GET | /api/batch-demo/status | حالة مهام الدفعات |
| GET | /api/batch-demo/jobs | آخر المهام المنفذة |
| GET | /api/batch-demo/jobs/{jobName} | حالة مهمة محددة |
| POST | /api/batch-demo/sales-report | تشغيل تقرير المبيعات (Manual) |
| POST | /api/batch-demo/restock | تشغيل إعادة الشحن (Manual) |
| POST | /api/batch-demo/cleanup | تشغيل تنظيف البيانات (Manual) |

---
**تم إنشاء هذا التوثيق ضمن متطلبات مشروع مادة البرمجة المتوازية 2026**
