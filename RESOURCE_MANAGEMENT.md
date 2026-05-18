# إدارة الموارد الحاسوبية وتوزيع الأحمال (NFR2 + NFR5)

## الملخص
تم تنفيذ **4 آليات** لإدارة الموارد و**3 استراتيجيات** لتوزيع الأحمال لضمان عدم استهلاك الموارد بشكل مفرط وعدم تأخر الاستجابة.

---

## NFR2: إدارة الموارد الحاسوبية (Resource Management & Capacity Control)

### 1. Rate Limiting (Token Bucket Algorithm)

**الملفات:**
- `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/annotation/RateLimited.java`
- `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/aspect/RateLimitingAspect.java`

**آلية العمل:**
- كل طلب يستهلك "Token" من Bucket
- Bucket يُعاد تعبئته تلقائياً كل فترة زمنية
- عند نفاد التوكنات: يُرفض الطلب فوراً (429 Too Many Requests)

**الإعدادات:**
| Endpoint | السعة | إعادة التعبئة | الفترة |
|----------|-------|--------------|--------|
| `POST /api/orders` | 20 طلب | 20 توكن | 1 دقيقة |
| `POST /api/orders/checkout/{cartId}` | 15 طلب | 15 توكن | 1 دقيقة |
| `GET /api/resource-demo/rate-limit-test` | 5 طلبات | 5 توكن | 1 دقيقة (Demo) |

**مثال الاستخدام:**
```java
@RateLimited(capacity = 20, refillTokens = 20, refillDuration = 1)
@CircuitBreakerEnabled(failureThreshold = 5, recoveryTimeout = 30000)
public ResponseEntity<?> createOrder(...) { ... }
```

### 2. Circuit Breaker (حماية من الانهيار المتسلسل)

**الملفات:**
- `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/annotation/CircuitBreakerEnabled.java`
- `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/aspect/CircuitBreakerAspect.java`

**آلية العمل:**
- **CLOSED**: الوضع الطبيعي، جميع الطلبات تمر
- **OPEN**: بعد 5 أخطاء متتالية، الطلبات تُرفض فوراً
- **HALF_OPEN**: بعد 30 ثانية، اختبار إعادة الاتصال
  - إذا نجحت 3 محاولات → CLOSED
  - إذا فشلت → OPEN

**الحالات:**
```
CLOSED → [5x Failure] → OPEN → [30s] → HALF_OPEN → [3x Success] → CLOSED
                                            ↓
                                     [1x Failure] → OPEN
```

### 3. Resource Monitor (مراقبة دورية)

**الملف:** `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/service/ResourceMonitorService.java`

**ما يتم مراقبته كل 30 ثانية:**
- **Heap Memory**: Used / Max / Usage%
- **Thread Pool**: Active / PoolSize / Completed / QueueSize
- **System Load**: Average load على النظام

**التحذيرات:**
- ⚠️ Heap > 80% → تحذير في الـlogs
- ⚠️ Queue Remaining < 10 → تحذير Queue ممتلئة

### 4. Connection Pool (HikariCP)

**الإعدادات في `application.yaml`:**
```yaml
hikari:
  maximum-pool-size: 20
  minimum-idle: 5
  idle-timeout: 300000
  max-lifetime: 1800000
  connection-timeout: 20000
```

**الغرض:**
- منع إنشاء Connections غير محدود
- إعادة استخدام Connections الخاملة
- رفض الطلبات التي تتجاوز timeout (20 ثانية)

---

## NFR5: توزيع الأحمال (Load Distribution)

### 1. Round-Robin Load Balancer

**الملف:** `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/service/LoadBalancerService.java`

**آلية العمل:**
- توزيع المهام بالتساوي على العُقد المتاحة
- يتم التتبع باستخدام `AtomicInteger counter`

```
Task-1 → Node-1
Task-2 → Node-2
Task-3 → Node-3
Task-4 → Node-1 (يعيد الدورة)
```

### 2. Weighted Round-Robin

**الآلية:**
- كل عقدة لها "وزن" يحدد قدرتها
- العقدة الأقوى (وزن 3) تستقبل 3x المهام أكثر من الضعيفة (وزن 1)

**مثال:**
```
Node-1 (weight=3): 50% من المهام
Node-2 (weight=2): 33% من المهام
Node-3 (weight=1): 17% من المهام
```

### 3. Resource-Based Distribution

**الملف:** `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/health/ResourceHealthIndicator.java`

**الآلية:**
- فحص صحة العقدة قبل إرسال مهمة إليها
- إذا كانت العقدة تحت ضغط (Heap > 85%) → لا يُرسل لها

### 4. Horizontal Scaling Strategy (الاستراتيجية في الإنتاج)

```
┌─────────────┐     ┌──────────────┐     ┌─────────────────┐
│   Client    │────▶│   Nginx      │────▶│  Instance 1     │
└─────────────┘     │  (Load Bal)  │     │  Port 8080      │
                    │              │────▶│  Instance 2     │
                    └──────────────┘     │  Port 8081      │
                                         │  Instance 3     │
                                         │  Port 8082      │
                                         └─────────────────┘
```

**التقنيات المُقترحة:**
- **Nginx/HAProxy**: Reverse Proxy + Load Balancing
- **Spring Cloud Gateway**: API Gateway + Rate Limiting
- **Eureka**: Service Discovery
- **Kubernetes**: Auto-scaling Pods

---

## API Endpoints للعرض التوضيحي

| Endpoint | الغرض |
|----------|-------|
| `GET /api/resource-demo/status` | عرض حالة الموارد |
| `GET /api/resource-demo/rate-limit-test` | اختبار Rate Limiting (5 req/min) |
| `GET /api/resource-demo/load-balancer/nodes` | عرض العقد |
| `GET /api/resource-demo/load-balancer/distribute` | توزيع Round-Robin |
| `GET /api/resource-demo/load-balancer/weighted` | توزيع Weighted |

---

**✅ NFR2 و NFR5 مُنجزان بالكامل مع توثيق شامل.**
