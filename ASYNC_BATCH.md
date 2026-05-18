# المعالجة غير المتزامنة والدفعات (NFR3 + NFR4)

## الملخص
تم تنفيذ نظام كامل للمعالجة غير المتزامنة (Async) عبر RabbitMQ ونظام معالجة البيانات على دفعات (Batch Processing) باستخدام Chunk Processing.

---

## NFR3: المعالجة غير المتزامنة (Asynchronous Queues)

### المشكلة
عند إنشاء طلب، المستخدم لا يحتاج للانتظار حتى:
- إنشاء الفاتورة
- إرسال إشعار البريد الإلكتروني
- تسجيل Audit Log

### الحل
نقل هذه المهام إلى **Queue خارجي** (RabbitMQ) يُعالجها Thread منفصل.

### المكونات

#### 1. RabbitMQ Configuration
**الملف:** `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/config/RabbitMQConfig.java`

```
┌─────────────────┐      ┌─────────────────┐      ┌─────────────────┐
│  order.exchange │─────▶│   order.queue   │─────▶│  AsyncInvoice   │
│    (Direct)     │      │  (main queue)   │      │   Service       │
└─────────────────┘      └─────────────────┘      └─────────────────┘
                                │
                                │ x-dead-letter-exchange=order.dlx
                                ▼
                        ┌─────────────────┐
                        │    order.dlq    │─────▶ DeadLetterQueueService
                        │ (dead letter)   │      (handles failures)
                        └─────────────────┘
```

**إعدادات الـQueue:**
- `x-dead-letter-exchange`: order.dlx
- `x-dead-letter-routing-key`: order.failed
- `x-message-ttl`: 300000ms (5 دقائق)

#### 2. Async Invoice Service
**الملف:** `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/service/AsyncInvoiceService.java`

- `@RabbitListener(queues = "order.queue")` - مستقل تماماً عن HTTP Thread
- يُنشئ Invoice حقيقية مع ضريبة 15%
- يُحاكي إرسال بريد إلكتروني
- يُسجل في Audit Log

**نموذج الفاتورة:**
```java
Invoice {
  invoiceNumber: "INV-20260509-0001"
  totalAmount: 100.00
  taxAmount: 15.00      // 15%
  finalAmount: 115.00
  status: GENERATED
  paymentMethod: "BALANCE_DEDUCT"
  issuedAt: 2026-05-09T10:30:00
}
```

#### 3. Dead Letter Queue (DLQ)
**الملف:** `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/service/DeadLetterQueueService.java`

- عند فشل الرسالة 3 مرات → تُرسل تلقائياً إلى `order.dlq`
- `DeadLetterQueueService` يستقبل الرسالة ويسجلها
- يضمن **عدم فقدان أي بيانات**

#### 4. Audit Log Service
**الملف:** `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/service/AuditLogService.java`

- `@Async` - تسجيل الأحداث خارج المسار الرئيسي
- يتتبع: INVOICE_GENERATED, EMAIL_SENT, DLQ_MESSAGE, BATCH_COMPLETED
- يُخزن في جدول `audit_logs`

**أنواع الأحداث:**
| Event Type | Entity | Action | الغرض |
|------------|--------|--------|-------|
| INVOICE_GENERATED | Invoice | CREATE | فاتورة أُنشئت |
| EMAIL_SENT | Invoice | SEND | إشعار أُرسل |
| DLQ_MESSAGE | RabbitMQ | PROCESS | رسالة فاشلة |
| BATCH_COMPLETED | BatchJob | GENERATE | مهمة دفعات انتهت |

### API Endpoints - Async Demo

| Endpoint | Method | الوصف |
|----------|--------|-------|
| `/api/async-demo/status` | GET | حالة النظام غير المتزامن |
| `/api/async-demo/invoices/order/{orderId}` | GET | عرض الفاتورة لطلب |
| `/api/async-demo/audit-logs` | GET | آخر 50 سجل |
| `/api/async-demo/audit-logs/{eventType}` | GET | سجلات حدث محدد |

---

## NFR4: معالجة البيانات على دفعات (Batch Processing)

### المشكلة
معالجة بيانات ضخمة (آلاف الطلبات/المنتجات) دفعة واحدة تستهلك ذاكرة كبيرة وتُبطئ النظام.

### الحل
تقسيم البيانات إلى **Chunks** (دفعات صغيرة) ومعالجة كل دفعة على حدة.

### المكونات

#### 1. Batch Processing Service
**الملف:** `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/service/BatchProcessingService.java`

**Chunk Processing:**
```java
while (true) {
    Pageable pageable = PageRequest.of(pageNumber, chunkSize); // 100 عنصر
    Page<Order> orderPage = orderRepository.findAll(pageable);
    // معالجة 100 طلب فقط
    pageNumber++;
    Thread.sleep(200); // تخفيف الضغط
}
```

**المهام المتاحة:**

| المهمة | Chunk Size | الوصف |
|--------|------------|-------|
| Daily Sales Report | 100 | حساب الإيرادات من جميع الطلبات |
| Restock Products | 50 | إعادة شحن المخزون لجميع المنتجات |
| Cleanup Old Data | 500 | حذف البيانات القديمة |

#### 2. Batch Job Entity
**الملف:** `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/model/BatchJob.java`

```java
BatchJob {
  jobName: "DAILY_SALES_REPORT_20260509_0200"
  status: RUNNING → COMPLETED
  totalItems: 5000
  processedItems: 5000
  failedItems: 0
  chunkSize: 100
  progressPercent: 100
  resultSummary: "إجمالي الطلبات: 5000 | الإيرادات: 15000.00"
}
```

#### 3. Batch Scheduler
**الملف:** `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/scheduler/BatchScheduler.java`

**الجدولة:**
| المهمة | التوقيت | الوصف |
|--------|---------|-------|
| Daily Sales Report | `0 0 2 * * ?` (2:00 AM) | تقرير المبيعات اليومية |
| Restock Products | `fixedRate=60000` (كل 60s) | إعادة شحن تلقائي |
| Cleanup Old Data | `0 0 4 ? * SUN` (Sunday 4AM) | تنظيف البيانات القديمة |

### API Endpoints - Batch Demo

| Endpoint | Method | الوصف |
|----------|--------|-------|
| `/api/batch-demo/status` | GET | ملخص مهام الدفعات |
| `/api/batch-demo/jobs` | GET | آخر 20 مهمة |
| `/api/batch-demo/jobs/{jobName}` | GET | حالة مهمة محددة |
| `/api/batch-demo/sales-report` | POST | تشغيل تقرير المبيعات يدوياً |
| `/api/batch-demo/restock` | POST | تشغيل إعادة الشحن يدوياً |
| `/api/batch-demo/cleanup` | POST | تشغيل التنظيف يدوياً |

---

## تدفق البيانات الكامل

```
┌─────────────┐
│   Client    │──▶ POST /api/orders
└─────────────┘     (يرجع فوراً)
         │
         ▼
┌─────────────────────────┐
│ OrderService.createOrder()│
│  - check stock          │
│  - deduct balance       │
│  - save Order           │
│  - rabbitTemplate.send() │──▶ RabbitMQ
└─────────────────────────┘         │
         │                            ▼
         │                   ┌─────────────────┐
         │                   │   order.queue   │
         │                   └─────────────────┘
         │                            │
         │                            ▼
         │                   ┌─────────────────────┐
         │                   │ AsyncInvoiceService │
         │                   │  @RabbitListener    │
         │                   │  - generateInvoice() │
         │                   │  - save Invoice     │
         │                   │  - sendEmail()     │
         │                   │  - auditLog()       │
         │                   └─────────────────────┘
         │                            │
         ▼                            ▼
┌─────────────────┐          ┌─────────────────┐
│   Batch Jobs    │          │   Audit Logs    │
│  (Scheduled)    │          │   (Async)       │
│  - Sales Report │          │  - Invoice Gen  │
│  - Restock      │          │  - Email Sent   │
│  - Cleanup      │          │  - Batch Done   │
└─────────────────┘          └─────────────────┘
```

---

**✅ NFR3 و NFR4 مُنجزان بالكامل مع نظام RabbitMQ + DLQ + Chunk Processing.**
