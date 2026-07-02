# نقاط التزامن ومعالجة Race Condition (المتطلب غير الوظيفي الأول)

## الملخص

تم تنفيذ **4 آليات متوازية** لحماية البيانات المشتركة من التعارض (Race Condition) عندما يحاول عدة مستخدمين شراء نفس المنتج في نفس الوقت.

---

## 1. الآليات المُطبّقة

### A. Optimistic Locking (القفل التفاؤلي)

- **الموقع**: `Product.version` (@Version)
- **الطريقة**: JPA تتحقق تلقائياً من رقم الإصدار قبل UPDATE
- **السلوك**: إذا تغيّر `version` بين القراءة والكتابة → يرمى `ObjectOptimisticLockingFailureException`
- **الملف**: `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/model/Product.java:24-25`

```java
@Version
private Integer version;
```

### B. Pessimistic Locking (القفل التشاؤمي)

- **الموقع**: `ProductRepository.findByIdWithLock()`
- **الطريقة**: `SELECT FOR UPDATE` على مستوى قاعدة البيانات
- **السلوك**: يقفل الصف أثناء القراءة حتى تنتهي المعاملة
- **الملف**: `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/repository/ProductRepository.java:12-14`

```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT p FROM Product p WHERE p.id = :id")
Optional<Product> findByIdWithLock(Long id);
```

### C. Spring Retry (إعادة المحاولة التلقائية)

- **الموقع**: `OrderService.createOrder()` و `checkoutFromCart()`
- **الطريقة**: `@Retryable` يُعيد المحاولة تلقائياً عند `ObjectOptimisticLockingFailureException`
- **الإعداد**: 5 محاولات كحد أقصى، Delay 200ms يتضاعف (Exponential Backoff)
- **الملف**: `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/service/OrderService.java:36-40`

```java
@Retryable(
    retryFor = {ObjectOptimisticLockingFailureException.class},
    maxAttempts = 5,
    backoff = @Backoff(delay = 200, multiplier = 2, maxDelay = 2000)
)
```

### D. @Recover (معالجة الفشل النهائي)

- **الموقع**: `OrderService.recoverCreateOrder()` و `recoverCheckoutFromCart()`
- **الطريقة**: إذا فشلت جميع المحاولات الـ5، تُنفّذ طريقة الـRecovery
- **السلوك**: تُسجّل خطأ وترمي رسالة مناسبة للمستخدم
- **الملف**: `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/service/OrderService.java:92-97`

### E. Thread-Safe Cart Operations (تزامن السلة)

- **الموقع**: `CartService.addToCart()`
- **الطريقة**: `synchronized` على طريقة إضافة المنتج للسلة
- **الهدف**: منع تعديلات متزامنة على نفس سلة المستخدم
- **الملف**: `@/Users/ROG/IdeaProjects/ecommerce_engine/src/main/java/com/ecommerceengine/ecommerce_engine/service/CartService.java:30`

```java
public synchronized Cart addToCart(AddToCartRequest request) { ... }
```

---

## 2. تدفق Race Condition (عند شراء متزامن)

```
User A & User B → يريدان شراء نفس المنتج (مخزون = 1)

[Optimistic Locking Flow]
1. User A يقرأ المنتج (version=5)
2. User B يقرأ المنتج (version=5)
3. User A يخصم المخزون → save() → version تصبح 6 ✅
4. User B يخصم المخزون → save() → JPA تُلاحظ version تغيّر (5→6)
5. → يرمى ObjectOptimisticLockingFailureException
6. → Spring Retry يُعيد المحاولة (يُعيد قراءة المنتج بـ version=6)
7. → User B يرى المخزون = 0 → يرمى "الكمية غير متوفرة" ✅

[Result]
- لا يُباع منتج أكثر من المخزون المتاح
- المستخدم B يحصل على رسالة واضحة
```

---

## 3. إثبات العملية (Stress Test)

### الطريقة الأولى: API Endpoint مباشر

- **الـEndpoint**: `GET /api/demo/race-condition`
- **الملف**: `RaceConditionDemoController.java`
- **الاستخدام**: افتح Swagger وشغّل:
  ```
  GET /api/demo/race-condition?concurrentUsers=10&quantityPerUser=1
  ```
- **النتيجة المتوقعة**:
  ```json
  {
    "initialStock": 5,
    "concurrentUsers": 10,
    "actualSuccess": 5,
    "actualFailures": 5,
    "finalStock": 0,
    "raceConditionProtected": true,
    "oversellingDetected": false
  }
  ```

### الطريقة الثانية: ConcurrencyTest.java

- **الملف**: `@/Users/ROG/IdeaProjects/ecommerce_engine/src/test/java/com/ecommerceengine/ecommerce_engine/RaceConditionStressTest.java`
- **الوصف**: يُجري 10 threads متزامنة على منتج بمخزون 5
- **التحقق**: `assertEquals(INITIAL_STOCK, successCount + finalStock)`

---

## 4. مقارنة الاستراتيجيات


| الاستراتيجية            | الاستخدام الأمثل            | الأداء         | التعقيد |
| ----------------------- | --------------------------- | -------------- | ------- |
| **Optimistic Locking**  | قراءات متكررة، كتابات نادرة | عالٍ           | منخفض   |
| **Pessimistic Locking** | كتابات مكثفة، مخزون محدود   | أقل (blocking) | منخفض   |
| **Spring Retry**        | مع Optimistic Locking       | عالٍ + مرن     | متوسط   |
| **synchronized**        | تزامن على مستوى JVM         | متوسط          | منخفض   |


---

## 5. نقاط التزامن المُوثّقة (Synchronization Points)


| ID  | الموقع                                 | الآلية                                     | الغرض                    |
| --- | -------------------------------------- | ------------------------------------------ | ------------------------ |
| S1  | `Product.version`                      | Optimistic Locking                         | منع خصم مخزون متزامن     |
| S2  | `ProductRepository.findByIdWithLock()` | Pessimistic Write                          | قفل تشاؤمي اختياري       |
| S3  | `OrderService.createOrder()`           | @Retryable (5x)                            | إعادة محاولة تلقائية     |
| S4  | `OrderService.checkoutFromCart()`      | @Retryable (5x) + Pessimistic Lock اختياري | حماية checkout من السلة  |
| S5  | `CartService.addToCart()`              | synchronized                               | منع تعديل السلة المتزامن |
| S6  | `User.balance`                         | @Transactional                             | خصم الرصيد بأمان         |


---

**✅ المتطلب غير الوظيفي الأول مُنجز بالكامل مع إثبات عملي.**