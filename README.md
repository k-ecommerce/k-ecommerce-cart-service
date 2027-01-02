# k-ecommerce-cart-service

Sepet mikroservisi. **Java 25 + Spring Boot 3.5.16** ile geliştirilmiştir. Sepet verisi **Redis**'te tutulur; ürün doğrulaması için **Products Service'e senkron REST çağrısı** yapar ve **Kafka** üzerinden checkout/sipariş olaylarını yönetir.

## Mimarî ve akış

1. `POST /api/cart/items` çağrısında ürünün varlığı ve **güncel adı/fiyatı** `PRODUCTS_SERVICE_URL` üzerinden `GET /api/products/{id}` ile senkron olarak alınır.
2. Sepet, `cart:<userId>` anahtarıyla Redis'e JSON olarak yazılır ve **7 gün TTL** ile saklanır. (Dokümandaki `cart:{userId}` gösterimi `userId` yer tutucusunu ifade eder; örnek anahtar: `cart:demo-user`.)
3. `POST /api/cart/checkout` çağrısında `cart.checked-out` event'i Kafka'ya yayınlanır. Sepet bu aşamada **silinmez**.
4. Order Service `order.completed` event'i yayınladığında bu servis ilgili kullanıcının sepetini Redis'ten siler.

Kullanıcı kimliği `X-User-Id` header'ından alınır. APISIX gateway'i isteği değiştirmeden yönlendirir; kimlik doğrulama bu servis kapsamında olmadığı için header doğrudan kullanılır. İleride gateway'de JWT doğrulanıp `sub` değeri bu header'a yazılabilir. Keycloak `sub` değeri veya `demo-user` gibi herhangi bir string kullanılabilir.

## API

Base path: `/api/cart` — varsayılan port: `8082`

Tüm isteklerde `X-User-Id` header'ı zorunludur (boş/eksikse `400 Bad Request`).

| Metot | Yol | Açıklama | Başarılı yanıt |
|---|---|---|---|
| `GET` | `/api/cart` | Kullanıcının sepetini getirir; yoksa boş sepet döner | `200 OK` |
| `POST` | `/api/cart/items` | Ürün ekler; aynı ürün varsa adedini artırır ve güncel fiyatı yeniler | `200 OK` |
| `DELETE` | `/api/cart/items/{productId}` | Ürünü sepetten çıkarır (yoksa sepeti değiştirmez) | `200 OK` |
| `POST` | `/api/cart/checkout` | Checkout başlatır ve `cart.checked-out` event'i yayınlar | `202 Accepted` |
| `GET` | `/actuator/health` | Sağlık kontrolü | `200 OK` |

Hata durumları:

- Ürün Products Service'te bulunamazsa `404 Not Found`
- Products Service'e ulaşılamazsa `503 Service Unavailable`
- Boş sepetle checkout `409 Conflict`
- Geçersiz gövde / `quantity < 1` `400 Bad Request`
- Kafka'ya event yayınlanamazsa `503 Service Unavailable`

### Örnek istekler

```bash
USER_ID=demo-user

# Boş sepet
curl -sS http://localhost:8082/api/cart -H "X-User-Id: $USER_ID"

# Ürün ekle (productId, products-service'ten alınır)
curl -sS -X POST http://localhost:8082/api/cart/items \
  -H 'Content-Type: application/json' \
  -H "X-User-Id: $USER_ID" \
  -d '{"productId":"<PRODUCT_ID>","quantity":2}'

# Ürün çıkar
curl -sS -X DELETE http://localhost:8082/api/cart/items/<PRODUCT_ID> \
  -H "X-User-Id: $USER_ID"

# Checkout
curl -sS -X POST http://localhost:8082/api/cart/checkout \
  -H "X-User-Id: $USER_ID"
```

Checkout yanıtı:

```json
{
  "checkoutId": "b3d1cf36-c66a-4bf2-996b-74d77fb0b6db",
  "status": "CHECKED_OUT",
  "totalAmount": 3899.70,
  "itemCount": 1
}
```

### Sepet yanıtı

```json
{
  "userId": "demo-user",
  "items": [
    {
      "productId": "307af431-0432-4b95-bda8-82d78be27989",
      "productName": "Mechanical Keyboard",
      "unitPrice": 1299.90,
      "quantity": 3,
      "lineTotal": 3899.70,
      "addedAt": "2026-12-28T17:39:25.123Z"
    }
  ],
  "totalAmount": 3899.70,
  "updatedAt": "2026-12-28T17:39:25.123Z"
}
```

## Kafka sözleşmesi

Tüm mesajlar ortak zarfı kullanır (bu repo kendi contract sınıflarını içerir, ortak modül yoktur):

```json
{
  "eventId": "uuid",
  "eventType": "cart.checked-out",
  "correlationId": "uuid",
  "timestamp": "ISO-8601",
  "payload": {}
}
```

### Üretilen: `cart.checked-out`

- **Topic / eventType:** `cart.checked-out`
- **Key:** `userId`
- **correlationId:** `checkoutId` ile aynıdır.
- **Payload:**

```json
{
  "checkoutId": "uuid",
  "userId": "demo-user",
  "items": [
    {
      "productId": "uuid",
      "productName": "Mechanical Keyboard",
      "quantity": 3,
      "unitPrice": 1299.90,
      "lineTotal": 3899.70
    }
  ],
  "totalAmount": 3899.70
}
```

Yayınlama senkron beklenir (5 sn timeout); Kafka'ya yazılamazsa checkout `503` döner ve sepet korunur.

### Tüketilen: `order.completed`

- **Topic:** `order.completed` — consumer group: `cart-service`
- **Payload alanlarından `userId`** okunur ve `cart:<userId>` Redis anahtarı silinir. İşlem idempotenttir; olay birden çok kez gelse bile sepet silme tekrarı zararsızdır.
- Bozuk JSON veya beklenmeyen `eventType` loglanır ve atlanır.

```json
{
  "orderId": "uuid",
  "checkoutId": "uuid",
  "userId": "demo-user",
  "paymentId": "uuid",
  "totalAmount": 3899.70
}
```

## Ortam değişkenleri

| Değişken | Varsayılan | Açıklama |
|---|---|---|
| `REDIS_HOST` | `localhost` | Redis host'u |
| `REDIS_PORT` | `6379` | Redis portu |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka bootstrap adresi |
| `PRODUCTS_SERVICE_URL` | `http://localhost:8081` | Products Service taban URL'i |
| `SERVER_PORT` | `8082` | HTTP portu |

TTL `cart.ttl-days` property'si ile 7 gün olarak ayarlanmıştır (`application.yml`).

## Derleme ve test

Gereksinimler: JDK 25 (veya Docker). Maven Wrapper dahildir.

```bash
# 14 birim testi (CartService, CartStore, CartEventConsumer)
./mvnw test

# Paketleme / Docker imajı
./mvnw -DskipTests package
docker build -t k-ecommerce-cart-service .
```

## Yapı

```
src/main/java/com/kecommerce/cart
├── client      ProductClient (RestClient), ProductSnapshot
├── config      ProductsClientConfig (base URL + timeout)
├── contract    EventEnvelope, CheckoutPayload, CheckoutItem, OrderCompletedPayload
├── domain      Cart, CartItem
├── kafka       CartEventPublisher, CartEventConsumer
├── service     CartService, hata sınıfları
├── store       CartStore (Redis, TTL)
└── web         CartController, GlobalExceptionHandler
```

## Notlar

- Redis'te TTL doğrulaması: `docker compose exec redis redis-cli TTL cart:demo-user` → `604800` (7 gün).
- Fiyat, sepetin oluşturulduğu andaki ürün fiyatıdır; ürün tekrar eklendiğinde güncel fiyat ve ad Products Service'ten yeniden çekilir.
- Bu demo kapsamında stok kontrolü, rezervasyon ve ödeme iptalinde sepet geri yükleme akışı yoktur; `order.cancelled` sonrasında sepet kullanıcıda kalır.
