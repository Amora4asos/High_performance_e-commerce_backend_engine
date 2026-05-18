# High-Performance E-Commerce Backend Engine

---

## نظرة عامة 

هذا مشروع **محرك تجارة إلكترونية عالي الأداء**، تم تصميمه وتنفيذه لإثبات فهم عميق لمبادئ **البرمجة المتوازية** و**أنظمة المعلومات الموزعة**. المشروع لا يقتصر على إنشاء CRUD API بسيط، بل يُركّز على **التحديات الحقيقية** التي تواجه أنظمة الإنتاج:

- كيف نحمي البيانات المشتركة عندما يشتري 100 مستخدم نفس المنتج في نفس الثانية؟
- كيف نضمن أن النظام لا ينهار تحت الضغط؟
- كيف نُبقي أوقات الاستجابة سريعة رغم المهام الثقيلة؟
- كيف نعالج بيانات ضخمة دون استهلاك كل الذاكرة؟
- كيف نوزع الأحمال على عدة خوادم؟

> **كل قرار تقني اتُّخذ في هذا المشروع له سبب هندسي واضح.**
> **كل سطر يحل مشكلة حقيقية.**

---

## المتطلبات الوظيفية المُنجزة (Functional Requirements)

### FR1: نظام المستخدمين (User Authentication)
**الملفات:** `UserController.java`, `UserService.java`, `User.java`

**ما تم:**
- تسجيل مستخدم جديد (`POST /api/users/register`)
- تسجيل دخول (`POST /api/users/login`)
- تخزين المستخدمين مع رصيد مالي (balance)

**لماذا بهذه الطريقة:**
> المستخدم هو المحور الأولي للنظام. بدون مستخدمين، لا يمكن إجراء عمليات شراء. استخدمنا **JPA Entity** مع تعليق `@Data` من Lombok لتقليل البويلربلايت (boilerplate) وتحسين قابلية القراءة. الرصيد (`balance`) مخزن كـ `Double` لأننا نحتاج لعمليات خصم/إضافة سريعة — في الإنتاج قد نستخدم `BigDecimal` لكل العمليات المالية.

---

### FR2: نظام المنتجات (Product Catalog)
**الملفات:** `ProductController.java`, `ProductService.java`, `Product.java`

**ما تم:**
- عرض كل المنتجات (`GET /api/products`)
- عرض منتج محدد مع Cache (`GET /api/products/{id}`)
- إدارة المخزون (stockQuantity)

**لماذا بهذه الطريقة:**
> قراءة المنتجات هي **أكثر عملية تكراراً** في أي نظام تجارة إلكترونية. بدون Cache، كل طلب يذهب لقاعدة البيانات = ** bottleneck**. استخدمنا **Redis + `@Cacheable`** لتخزين المنتجات في الذاكرة السريعة. عند تغير المخزون، `@CacheEvict` يمسح الكاش تلقائياً — هذا يضمن **consistency** بين Cache وDB.

> استخدام `@Version` للـOptimistic Locking قرار استراتيجي: المنتجات هي **المورد المشترك الأكثر争夺اً** (contended resource) في النظام.

---

### FR3: نظام السلة (Shopping Cart)
**الملفات:** `CartController.java`, `CartService.java`, `Cart.java`, `CartItem.java`

**ما تم:**
- إضافة منتج للسلة (`POST /api/cart/add`)
- عرض سلة المستخدم (`GET /api/cart/{userId}`)
- حذف عنصر من السلة (`DELETE /api/cart/{cartId}/items/{itemId}`)
- تحويل السلة إلى طلب

**لماذا بهذه الطريقة:**
> السلة هي **حالة مؤقتة** (transient state) قبل الشراء. فصلناها عن Order لأن:
> 1. المستخدم قد يُضيف/يُحذف قبل الشراء
> 2. نريد تتبع "السل المتروكة" (abandoned carts) للتحليل
> 3. `CartItem` كـ entity منفصلة يسمح بتعديل الكمية لكل منتج
>
> `synchronized` على `CartService.addToCart()` لمنع Race Condition عند مستخدم يُضيف منتجين في نفس الوقت.

---

### FR4: نظام الطلبات والدفع (Order & Payment)
**الملفات:** `OrderController.java`, `OrderService.java`, `Order.java`, `OrderItem.java`

**ما تم:**
- إنشاء طلب مباشر (`POST /api/orders`)
- إتمام الطلب من السلة (`POST /api/orders/checkout/{cartId}`)
- خصم الرصيد تلقائياً
- خصم المخزون تلقائياً
- عرض طلبات المستخدم (`GET /api/orders/user/{userId}`)

**لماذا بهذه الطريقة:**
> هذه **أهم عملية** في النظام وأكثرها حساسية. الدفع ليس مجرد `INSERT` — هو **transaction متعدد الخطوات**:
> 1. ✅ التحقق من وجود المستخدم والمنتج
> 2. ✅ التحقق من توفر المخزون
> 3. ✅ التحقق من كفاية الرصيد
> 4. ✅ خصم المخزون (مع Locking)
> 5. ✅ خصم الرصيد
> 6. ✅ إنشاء Order + OrderItems
> 7. ✅ مسح Cache
> 8. ✅ إرسال حدث لـRabbitMQ
>
> كل هذه الخطوات ضمن **`@Transactional`** — إذا فشلت أي خطوة، **تتراجع كل العمليات** (rollback). هذا يضمن عدم فقدان المال أو المخزون.
>
> استخدام `@Retryable` مع `ObjectOptimisticLockingFailureException` حل ذكي: بدلاً من إرجاع خطأ للمستخدم فوراً، النظام يُعيد المحاولة **تلقائياً** حتى 5 مرات مع Exponential Backoff. هذا يُحسّن تجربة المستخدم بشكل كبير.

---

## المتطلبات غير الوظيفية المُنجزة (Non-Functional Requirements NFR1-NFR5)

### NFR1: حماية البيانات المشتركة من التضارب (Concurrent Access & Data Integrity)
**الملفات:** `OrderService.java`, `ProductRepository.java`, `RaceConditionDemoController.java`, `SYNCHRONIZATION.md`

**المشكلة الهندسية:**
> عندما يشتري 100 مستخدم نفس المنتج (مثلاً iPhone بنسخة محدودة) في نفس اللحظة:
> - المنتج يقرأ stock = 5
> - 5 مستخدمين يخصمون في نفس الوقت
> - النتيجة: stock سالب أو بيع أكثر من المتوفر!

**الحلول المطبقة:**

| الآلية | الاستخدام | لماذا |
|--------|-----------|-------|
| **Optimistic Locking** (`@Version`) | `Product` entity | لا يُقفل الصف أثناء القراءة = أداء أعلى. الفحص يتم عند الكتابة. |
| **Pessimistic Locking** (`SELECT FOR UPDATE`) | `findByIdWithLock()` | يُقفل الصف فوراً = ضمان 100% للحماية. مفيد للعمليات الحرجة. |
| **Spring Retry** (`@Retryable`) | `createOrder()`, `checkoutFromCart()` | عند تعارف (conflict)، النظام يُعيد المحاولة تلقائياً. |
| **Exponential Backoff** | `delay=200ms, multiplier=2` | الانتظار يزداد: 200ms → 400ms → 800ms... يقلل الضغط على DB. |
| **`@Recover`** | `recoverCreateOrder()` | إذا فشلت كل المحاولات، يُرجع رسالة واضحة للمستخدم. |
| **`@Transactional`** | على كل عملية دفع | إما الكل ينجح أو الكل يتراجع (ACID). |

**العرض التوضيحي:**
- `GET /api/demo/race-condition` — محاكاة Race Condition مع Optimistic Locking
- `GET /api/demo/stock` — عرض المخزون الحالي

**منظور المهندس:**
> Optimistic Locking هو الاختيار الافتراضي لأن **معظم القراءات لا تتعارف** (read-heavy workload). Pessimistic Locking محجوز للحالات الحرجة فقط. Spring Retry يُحوّل **أخطاء مؤقتة** إلى **نجاحات تلقائية** — هذا هو الفرق بين نظام "يعمل" ونظام "يعمل بشكل جيد".

---

### NFR2: إدارة الموارد الحاسوبية ومراقبتها (Resource Management & Capacity Control)
**الملفات:** `RateLimited.java`, `RateLimitingAspect.java`, `CircuitBreakerEnabled.java`, `CircuitBreakerAspect.java`, `ResourceMonitorService.java`, `ResourceHealthIndicator.java`, `RESOURCE_MANAGEMENT.md`

**المشكلة الهندسية:**
> ما يحدث عندما يُرسل مستخدم 1000 طلب في الدقيقة؟
> ما يحدث عندما تنهار خدمة خارجية (RabbitMQ)؟
> ما يحدث عندما تصل الذاكرة إلى 95%؟

**الحلول المطبقة:**

#### 2.1 Rate Limiting (Token Bucket Algorithm)
**الملف:** `RateLimitingAspect.java`

```
Bucket سعة 20 توكن | يُعاد تعبئته كل دقيقة
كل طلب يستهلك توكن واحد
عند نفاد التوكنات → 429 Too Many Requests
```

**لماذا Token Bucket وليس Fixed Window؟**
> Token Bucket يسمح بـ **bursts** (تدفقات مفاجئة) قصيرة — مثلاً 20 طلبات في نفس الثانية — ثم يُبطئ تدريجياً. Fixed Window يُنشئ "spikes" في الحدود الزمنية. Token Bucket أكثر عدالة للمستخدمين.

#### 2.2 Circuit Breaker (State Machine)
**الملف:** `CircuitBreakerAspect.java`

```
CLOSED → [5 أخطاء متتالية] → OPEN → [30 ثانية] → HALF_OPEN
                                             ↓
                                    [3 نجاحات] → CLOSED
                                    [1 فشل] → OPEN
```

**لماذا Circuit Breaker؟**
> بدون Circuit Breaker، إذا انهارت خدمة خارجية (مثل Payment Gateway)، كل طلب سيحاول الاتصال → ينتظر timeout → يفشل. هذا يُبطئ النظام بأكمله. **Circuit Breaker يُوقف المحاولات الفاشلة مؤقتاً**، ويعطي الخدمة وقت للتعافي.

#### 2.3 Resource Monitor
**الملف:** `ResourceMonitorService.java`

- مراقبة Heap Memory كل 30 ثانية
- مراقبة Thread Pool (active, queue size)
- مراقبة System Load Average
- تحذير عند Heap > 85% أو Queue ممتلئة

**لماذا؟**
> "You can't improve what you don't measure." مراقبة الموارد تسمح باكتشاف المشاكل **قبل** أن تُصبح أزمة. التحذير عند 85% يعطينا **وقت استجابة** (headroom) قبل الانهيار.

#### 2.4 Connection Pool (HikariCP)
```yaml
hikari:
  maximum-pool-size: 20
  minimum-idle: 5
  connection-timeout: 20000
```

**لماذا؟**
> إنشاء Connection جديد لكل طلب يُبطئ النظام بشكل كبير. HikariCP هو **أسخر Connection Pool** في Java. الحد الأقصى 20 يمنع "connection exhaustion" — عندما تنتهي كل Connections ويبدأ النظام برفض الطلبات.

**العرض التوضيحي:**
- `GET /api/resource-demo/status` — حالة الموارد
- `GET /api/resource-demo/rate-limit-test` — اختبار Rate Limiting

---

### NFR3: المعالجة غير المتزامنة (Asynchronous Queues)
**الملفات:** `AsyncInvoiceService.java`, `RabbitMQConfig.java`, `DeadLetterQueueService.java`, `AuditLogService.java`, `ASYNC_BATCH.md`

**المشكلة الهندسية:**
> المستخدم ينشئ طلب. لماذا يجب أن ينتظر 2 ثانية حتى:
> - تُنشأ الفاتورة؟
> - يُرسل إشعار البريد الإلكتروني؟
> - تُسجل الـAudit Log؟
>
> هذه المهام لا تؤثر على الرد للمستخدم — المستخدم يهتم فقط بـ "تم الشراء بنجاح".

**الحل:**
```
HTTP Response (200ms) ←→ RabbitMQ Queue ←→ Async Processing (2-5 seconds)
```

**المكونات:**

#### 3.1 RabbitMQ with Dead Letter Queue (DLQ)
**الملف:** `RabbitMQConfig.java`

```
order.exchange → order.queue → AsyncInvoiceService
                          │
                          └── [فشل 3 مرات] → order.dlq → DeadLetterQueueService
```

**لماذا DLQ؟**
> في أنظمة الإنتاج، **فقدان رسالة واحدة = فقدان بيانات عميل**. DLQ يضمن أن أي رسالة فاشلة تُخزن للمراجعة بدلاً من الاختفاء. هذا مبدأ **"at-least-once delivery"**.

#### 3.2 Async Invoice Service
**الملف:** `AsyncInvoiceService.java`

- `@RabbitListener` يعمل في Thread منفصل
- يُنشئ Invoice حقيقية مع ضريبة 15%
- يُحاكي إرسال بريد إلكتروني
- يُسجل في Audit Log

**لماذا Invoice Entity وليس مجرد ملف؟**
> فاتورة هي **سجل قانوني** — يجب تخزينها في DB للأرشفة والاستعلام. رقم الفاتورة الفريد (`INV-20260509-0001`) يسمح بالبحث السريع.

#### 3.3 Audit Log Service
**الملف:** `AuditLogService.java`

- `@Async` — تسجيل خارج المسار الرئيسي
- يتتبع: INVOICE_GENERATED, EMAIL_SENT, DLQ_MESSAGE, BATCH_COMPLETED
- مفيد لـ **تحقيقات الأمان** (security investigations) و**تصحيح الأخطاء** (debugging)

**العرض التوضيحي:**
- `GET /api/async-demo/status` — حالة النظام غير المتزامن
- `GET /api/async-demo/invoices/order/{orderId}` — عرض الفاتورة
- `GET /api/async-demo/audit-logs` — سجلات التدقيق

**منظور المهندس:**
> فصل Concerns هو مبدأ أساسي. الطلب يُعالج في Thread واحد، الفاتورة في Thread آخر، الـAudit Log في Thread ثالث. هذا يعني أن فشل إرسال البريد الإلكتروني **لا يؤثر** على نجاح الطلب.

---

### NFR4: معالجة البيانات الضخمة على دفعات (Batch Processing)
**الملفات:** `BatchProcessingService.java`, `BatchScheduler.java`, `BatchJob.java`, `BatchDemoController.java`

**المشكلة الهندسية:**
> كيف نُعالج 100,000 طلب لتوليد تقرير مبيعات؟
> إذا حملنا كل الطلبات في الذاكرة → `OutOfMemoryError`.
> إذا نفذنا query واحد ضخم → يُقفل قاعدة البيانات لفترة طويلة.

**الحل: Chunk Processing**
```java
while (hasMorePages) {
    Page<Order> chunk = orderRepository.findAll(PageRequest.of(page, 100));
    processChunk(chunk);
    page++;
    Thread.sleep(200); // تخفيف الضغط على DB
}
```

**المكونات:**

#### 4.1 BatchJob Entity
**الملف:** `BatchJob.java`

- `status`: PENDING → RUNNING → COMPLETED/FAILED
- `progressPercent`: نسبة الإنجاز 0-100%
- `processedItems`, `failedItems`, `totalItems`

**لماذا نتتبع حالة المهام؟**
> في أنظمة الإنتاج، Batch Jobs قد تعمل **لساعات**. نحتاج لمعرفة:
> - هل المهمة لا تزال تعمل؟
> - كم أنجزت؟
> - هل فشلت؟ ولماذا؟
>
> BatchJob Entity يُقدم **visibility** كاملة لعمليات background.

#### 4.2 المهام المجدولة
| المهمة | التوقيت | Chunk | الهدف |
|--------|---------|-------|-------|
| Daily Sales Report | 2:00 AM | 100 | تجنب أوقات الذروة (off-peak) |
| Restock Products | كل 60 ثانية | 50 | مراقبة مستمرة للمخزون |
| Cleanup Old Data | Sunday 4:00 AM | 500 | صيانة دورية للـDB |

**لماذا في أوقات محددة؟**
> المهام الثقيلة تُشغل في **أوقات خارج الذروة** (off-peak hours) لتقليل التأثير على المستخدمين. Sunday 4:00 AM هو وقت قياسي للـ"maintenance window" في أنظمة الإنتاج.

**العرض التوضيحي:**
- `GET /api/batch-demo/status` — ملخص المهام
- `GET /api/batch-demo/jobs` — آخر 20 مهمة
- `POST /api/batch-demo/sales-report` — تشغيل تقرير يدوياً
- `POST /api/batch-demo/restock` — تشغيل إعادة شحن يدوياً

---

### NFR5: توزيع الأحمال (Load Distribution)
**الملفات:** `LoadBalancerService.java`, `ResourceHealthIndicator.java`

**المشكلة الهندسية:**
> خادم واحد لا يمكنه معالجة 10,000 طلب/ثانية. كيف نوزع الأحمال؟

**الحلول المطبقة:**

#### 5.1 Round-Robin Load Balancer
**الملف:** `LoadBalancerService.java`

```
Task-1 → Node-1
Task-2 → Node-2
Task-3 → Node-3
Task-4 → Node-1 (يعيد الدورة)
```

**لماذا Round-Robin؟**
> بسيط، عادل، وسهل التنبؤ به. لكنه لا يأخذ بعين الاعتبار "حالة" العقدة.

#### 5.2 Weighted Round-Robin
```
Node-1 (weight=3): 50% من المهام  ←←← أقوى
Node-2 (weight=2): 33% من المهام
Node-3 (weight=1): 17% من المهام  ←←← أضعف
```

**لماذا Weighted؟**
> ليس كل الخوادم متساوية. خادم بـ 32 نواة يستحق مهام أكثر من خادم بـ 4 نواة.

#### 5.3 Resource-Based Distribution
**الملف:** `ResourceHealthIndicator.java`

- فحص صحة العقدة قبل التوزيع
- إذا كانت العقدة تحت ضغط (Heap > 85%) → لا يُرسل لها

**العرض التوضيحي:**
- `GET /api/resource-demo/load-balancer/nodes` — عرض العقد
- `GET /api/resource-demo/load-balancer/distribute` — توزيع Round-Robin
- `GET /api/resource-demo/load-balancer/weighted` — توزيع Weighted

**منظور المهندس:**
> هذا التطبيق يُظهر **المفهوم** فقط. في بيئة الإنتاج الحقيقية:
> - **Nginx/HAProxy** كـ Reverse Proxy
> - **Spring Cloud Gateway** + **Eureka** للـService Discovery
> - **Kubernetes Ingress** للـAuto-scaling
>
> لكن فهم المفهوم (Round-Robin vs Weighted) أساسي قبل استخدام الأدوات.

---

## التقنيات المستخدمة (Tech Stack)

| التقنية | الإصدار | الغرض |
|---------|---------|-------|
| **Spring Boot** | 4.0.6 | إطار العمل الأساسي |
| **Java** | 17 | اللغة البرمجية |
| **PostgreSQL** | Latest | قاعدة البيانات الرئيسية |
| **Spring Data JPA** | - | ORM والتعامل مع DB |
| **Redis** | Latest | Cache (تسريع القراءة) |
| **RabbitMQ** | Latest | Messaging غير متزامن |
| **Spring AOP** | - | تتبع الأداء والأحداث |
| **Spring Retry** | 2.0.10 | إعادة المحاولة التلقائية |
| **Spring AMQP** | - | RabbitMQ Integration |
| **Lombok** | - | تقليل البويلربلايت |
| **Maven** | - | إدارة التبعيات |

---

## هيكل المشروع (Project Structure)

```
ecommerce_engine/
├── src/main/java/com/ecommerceengine/ecommerce_engine/
│   ├── annotation/           # Custom Annotations (@RateLimited, @CircuitBreakerEnabled)
│   ├── aspect/               # AOP Aspects (Performance, RateLimiting, CircuitBreaker)
│   ├── config/             # Configuration (RabbitMQ with DLQ)
│   ├── controller/         # REST Controllers (8 controllers)
│   ├── health/             # Resource Health Checks
│   ├── model/              # JPA Entities (User, Product, Order, OrderItem, Cart, CartItem, Invoice, AuditLog, BatchJob)
│   ├── repository/         # JPA Repositories
│   ├── scheduler/          # Scheduled Jobs (InventoryRestock, BatchScheduler)
│   └── service/            # Business Logic (11 services)
├── src/main/resources/
│   ├── application.yaml    # App Config (DB, Redis, RabbitMQ, HikariCP)
│   └── data.sql           # Initial Data (users, products)
├── Architecture.md         # Architecture Documentation
├── ASYNC_BATCH.md         # NFR3 + NFR4 Documentation
├── RESOURCE_MANAGEMENT.md # NFR2 Documentation
├── SYNCHRONIZATION.md     # NFR1 Documentation
└── README.md             # This file
```

---

## كيفية التشغيل (How to Run)

### المتطلبات المسبقة
1. **PostgreSQL** - قاعدة بيانات `ecommerce_db` (user: admin, pass: admin123)
2. **Redis** - على `localhost:6379`
3. **RabbitMQ** - على `localhost:5672` (user: guest, pass: guest)

### تشغيل المشروع
```bash
# تنظيف وتجميع
mvnw clean compile

# تشغيل
mvnw spring-boot:run
```

### الوصول للـAPI
- **Swagger UI:** `http://localhost:8080/swagger-ui.html`
- **Actuator Health:** `http://localhost:8080/actuator/health`
- **Actuator Metrics:** `http://localhost:8080/actuator/metrics`

---

## جميع API Endpoints

### المتطلبات الوظيفية
| Method | Endpoint | الوصف |
|--------|----------|-------|
| POST | `/api/users/register` | تسجيل مستخدم جديد |
| POST | `/api/users/login` | تسجيل دخول |
| GET | `/api/products` | عرض كل المنتجات |
| GET | `/api/products/{id}` | عرض منتج محدد (مع Cache) |
| POST | `/api/cart/add` | إضافة للسلة |
| GET | `/api/cart/{userId}` | عرض سلة المستخدم |
| DELETE | `/api/cart/{cartId}/items/{itemId}` | حذف عنصر من السلة |
| POST | `/api/orders` | إنشاء طلب مباشر |
| POST | `/api/orders/checkout/{cartId}` | إتمام الطلب من السلة |
| GET | `/api/orders/user/{userId}` | عرض طلبات المستخدم |

### NFR1: Concurrent Access (Race Condition Demo)
| Method | Endpoint | الوصف |
|--------|----------|-------|
| GET | `/api/demo/race-condition` | إثبات Race Condition |
| GET | `/api/demo/stock` | عرض المخزون الحالي |

### NFR2: Resource Management
| Method | Endpoint | الوصف |
|--------|----------|-------|
| GET | `/api/resource-demo/status` | حالة الموارد |
| GET | `/api/resource-demo/rate-limit-test` | اختبار Rate Limiting |
| GET | `/api/resource-demo/load-balancer/nodes` | عرض العقد |
| GET | `/api/resource-demo/load-balancer/distribute` | توزيع Round-Robin |
| GET | `/api/resource-demo/load-balancer/weighted` | توزيع Weighted |

### NFR3: Asynchronous Processing
| Method | Endpoint | الوصف |
|--------|----------|-------|
| GET | `/api/async-demo/status` | حالة النظام غير المتزامن |
| GET | `/api/async-demo/invoices/order/{orderId}` | عرض الفاتورة |
| GET | `/api/async-demo/audit-logs` | سجلات التدقيق |
| GET | `/api/async-demo/audit-logs/{eventType}` | سجلات حدث معين |

### NFR4: Batch Processing
| Method | Endpoint | الوصف |
|--------|----------|-------|
| GET | `/api/batch-demo/status` | ملخص المهام |
| GET | `/api/batch-demo/jobs` | آخر المهام |
| GET | `/api/batch-demo/jobs/{jobName}` | حالة مهمة محددة |
| POST | `/api/batch-demo/sales-report` | تشغيل تقرير المبيعات |
| POST | `/api/batch-demo/restock` | تشغيل إعادة الشحن |
| POST | `/api/batch-demo/cleanup` | تشغيل التنظيف |

---

## ملخص القرارات الهندسية الرئيسية (Key Engineering Decisions)

### 1. لماذا Optimistic Locking كافتراضي؟
> لأن **80% من العمليات قراءة فقط**. Optimistic Locking لا يُقفل الصف → أداء أعلى. Pessimistic Locking يُستخدم فقط عند الطلب.

### 2. لماذا Token Bucket للـRate Limiting؟
> يسمح بـbursts قصيرة ثم يُبطئ تدريجياً. أكثر عدالة من Fixed Window.

### 3. لماذا RabbitMQ وليس Kafka؟
> RabbitMQ أسهل في الإعداد والتشغيل. Kafka أفضل للـstreaming على مستوى enterprise. للمشروع الحالي، RabbitMQ + DLQ يفي بالغرض.

### 4. لماذا Chunk Processing للـBatch؟
> `PageRequest.of(page, 100)` يحمل 100 سجل فقط في الذاكرة في آن واحد. بدون Chunk Processing، 100,000 سجل في الذاكرة = `OutOfMemoryError`.

### 5. لماذا `@Async` + `@RabbitListener` معاً؟
> `@RabbitListener` يستقبل الرسائل. `@Async` يُنفذ المعالجة في Thread منفصل. هذا يعني أن Listener يستقبل الرسالة بسرعة، ثم الـThread Pool يعالجها.

### 6. لماذا HikariCP مع `max-pool-size: 20`؟
> حجم الـpool يجب أن يكون متناسب مع عدد Threads المتزامنة. لدينا 10 core threads + queue capacity 100. 20 connection يكفي مع توفير headroom.

### 7. لماذا `@Scheduled(fixedRate=30000)` للـResource Monitor؟
> 30 ثانية تعطي granularity كافية بدون إثقال النظام. مراقبة كل ثانية تُضيف overhead بدون فائدة.

---

## المستندات الإضافية

| الملف | المحتوى |
|-------|---------|
| `Architecture.md` | المعمارية الكاملة، Tech Stack، Synchronization Points، Bottleneck Analysis |
| `SYNCHRONIZATION.md` | تفاصيل NFR1: Optimistic/Pessimistic Locking، Spring Retry، Demo Endpoints |
| `RESOURCE_MANAGEMENT.md` | تفاصيل NFR2: Rate Limiting، Circuit Breaker، Resource Monitor، Connection Pool |
| `ASYNC_BATCH.md` | تفاصيل NFR3 + NFR4: RabbitMQ + DLQ، Chunk Processing، Batch Jobs |

---

## الخلاصة (Conclusion)

هذا المشروع ليس مجرد "كود يعمل" — إنه **تصميم هندسي متكامل** يعالج تحديات حقيقية في أنظمة الإنتاج:

| NFR | التحدي | الحل | النتيجة |
|-----|--------|------|---------|
| **NFR1** | Race Condition على المخزون | Optimistic Locking + Retry | بيانات متسقة حتى تحت الضغط |
| **NFR2** | استهلاك مفرط + انهيار خدمات | Rate Limiting + Circuit Breaker | النظام يبقى مستقراً |
| **NFR3** | مهام ثقيلة تُبطئ الرد | RabbitMQ Async + DLQ | رد سريع + معالجة موثوقة |
| **NFR4** | بيانات ضخمة تستهلك الذاكرة | Chunk Processing (Pageable) | معالجة آمنة لأي حجم بيانات |
| **NFR5** | خادم واحد لا يكفي | Load Balancer (Round-Robin) | قابلية التوسع الأفقي |

> **تم إنجاز جميع المتطلبات الوظيفية والغير وظيفية (FR + NFR1-NFR5) بنجاح.**
>
> **تم التحقق من Build:** `mvnw clean compile` ✅

---

**تم إنشاء هذا المشروع ضمن متطلبات مادة البرمجة المتوازية - الفصل الدراسي 2026**
