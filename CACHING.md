# Distributed Caching + Distributed Locks (Redis + Redisson)

## الهدف

تقليل الضغط على PostgreSQL عند قراءة المنتجات الأكثر طلباً عبر طبقة **Redis** موزعة (Distributed Cache)، مع **حماية من Cache Stampede (Thundering Herd)** في بيئة Multi-Instance Cluster.

## المكوّنات

| المكوّن | الملف | الدور |
|---------|-------|-------|
| Redis | `docker-compose.yaml` | خادم الكاش + القفل الموزع على المنفذ 6379 |
| إعداد الكاش | `config/RedisCacheConfig.java` | TTL، تسلسل JSON، أسماء الـ caches |
| إعداد Redisson | `config/RedissonConfig.java` | عميل Distributed Lock (Redisson) |
| القفل الموزع | `service/DistributedLockService.java` | Wrapper عام حول Redisson `RLock` |
| منع Stampede | `service/CacheStampedePreventionService.java` | Cache-Aside آمن من الـThundering Herd |
| قراءة منتج | `service/ProductService.getProductById()` | `@Cacheable("products")` + Stampede Guard |
| منتجات شائعة | `service/ProductService.getPopularProducts()` | `@Cacheable("popular-products")` |
| إبطال الكاش | `clearProductCache()` / `clearPopularProductsCache()` | عند تغيّر المخزون |
| Demo Endpoints | `controller/DistributedLockDemoController.java` | محاكاة 100 مستخدم متزامن |

## التدفق (الحالة العادية)

```
GET /api/products/{id}
    → ProductService.getProductById()
        → Redis hit?  → إرجاع فوري (Cache Hit)
        → Redis miss? → CacheStampedePreventionService.getProductSafely()
                          → Distributed Lock عبر Redis
                          → PostgreSQL → تخزين في Redis (TTL 30 دقيقة)
```

عند الشراء أو إعادة الشحن:

```
خصم/تحديث مخزون → @CacheEvict → مسح المنتج من Redis
```

## 🛡️ آلية Cache Stampede Prevention (المُضافة)

### المشكلة التي تحلها
في نظام **Multi-Instance** (مثل 3 خوادم Tomcat خلف Load Balancer)، عندما تنتهي صلاحية كاش منتج شعبي ويطلب 1000 مستخدم نفس المنتج في نفس الثانية، يحدث:

```
⚠️ 1000 Cache Miss → 1000 طلب إلى PostgreSQL = Database Overload
```

### الحل (Cache-Aside Pattern + Distributed Lock)

```
الطلب 1 ──┐
الطلب 2 ──┤
   ...    ├──> يحاولون الحصول على Distributed Lock على "lock:cache:product:1"
الطلب 1000┘
            │
            ▼
   ┌────────────────────────────────┐
   │ الطلب 1: ✅ حصل على القفل     │
   │ الطلب 2-1000: ⏳ ينتظرون       │
   └────────────────────────────────┘
            │
            ▼
   الطلب 1 يقرأ من PostgreSQL → يخزن في Redis → يحرر القفل
            │
            ▼
   الطلبات 2-1000 تقرأ من Redis (Cache Hit) ✅
```

### الملفات المعنية

| الملف | الوظيفة |
|-------|---------|
| [`DistributedLockService.java`](src/main/java/com/ecommerceengine/ecommerce_engine/service/DistributedLockService.java) | API عام للقفل الموزع (`executeWithLock`) |
| [`CacheStampedePreventionService.java`](src/main/java/com/ecommerceengine/ecommerce_engine/service/CacheStampedePreventionService.java) | منطق Stampede Prevention مع Double-Check Pattern |
| [`RedissonConfig.java`](src/main/java/com/ecommerceengine/ecommerce_engine/config/RedissonConfig.java) | إعداد عميل Redisson |
| [`DistributedLockDemoController.java`](src/main/java/com/ecommerceengine/ecommerce_engine/controller/DistributedLockDemoController.java) | اختبار 100 مستخدم متزامن |

## الإعداد (`application.yaml`)

```yaml
app:
  cache:
    products-ttl-minutes: 30
    popular-products-ttl-minutes: 15
    popular-product-ids: "1,2"
spring:
  cache:
    type: redis
  data:
    redis:
      host: localhost
      port: 6379
```

## نقاط API للتجربة

| Method | Endpoint | الوصف |
|--------|----------|-------|
| GET | `/api/products/{id}` | منتج واحد (مع كاش Redis + Stampede Guard) |
| GET | `/api/products/popular` | المنتجات الأكثر طلباً (كاش منفصل) |
| GET | `/api/demo/cache/product/{id}` | مقارنة زمن الاستدعاء الأول vs الثاني |
| DELETE | `/api/demo/cache/product/{id}` | مسح كاش منتج يدوياً |
| **GET** | **`/api/distributed-lock-demo/cache-stampede/{id}?concurrentUsers=100`** | **محاكاة 100 مستخدم متزامن** |
| **GET** | **`/api/distributed-lock-demo/test/{lockKey}?concurrentUsers=5&workSeconds=2`** | **اختبار القفل الموزع (Critical Section)** |
| **GET** | **`/api/distributed-lock-demo/status/{lockKey}`** | **حالة قفل معين** |

## تشغيل البيئة

```bash
docker compose up -d redis-cache postgres-db
```

## ✨ المميزات الإضافية عن NFR6 الأساسي

| الميزة | الفائدة |
|--------|---------|
| **Distributed Lock (Redisson)** | يمنع Race Condition بين JVMs مختلفة |
| **Cache Stampede Prevention** | يقلل DB Load بنسبة 90%+ عند TTL expiry |
| **Double-Check Pattern** | يضمن أن خيطاً واحداً فقط يضرب DB |
| **Lock Timeout + Lease Time** | يحمي من Deadlock في حالة فشل الخيط |
| **Force Unlock API** | للطوارئ (عمليات إدارية) |

## 🧪 إثبات العمل

### الطريقة 1: اختبار Cache Stampede
```bash
# 1. امسح الكاش
curl -X DELETE http://localhost:8080/api/demo/cache/product/1

# 2. شغّل 100 طلب متزامن
curl "http://localhost:8080/api/distributed-lock-demo/cache-stampede/1?concurrentUsers=100"

# المتوقّع في الرد:
# - cacheHits: ~99
# - dbHits: 1 (فقط خيط واحد!)
# - stampedePrevented: true
```

### الطريقة 2: اختبار Critical Section
```bash
# 5 خيوط تحاول دخول قسم حرج معاً
curl "http://localhost:8080/api/distributed-lock-demo/test/payment?concurrentUsers=5&workSeconds=2"

# المتوقّع:
# - enteredCriticalSection: 5 (يدخلون واحداً تلو الآخر)
# - المدة ≥ 10 ثوانٍ (5 × 2 ثانية)
# - serialExecution: true
```
