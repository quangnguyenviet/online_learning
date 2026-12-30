# Spring Profile — Ghi chú

Ghi lại kiến thức về Spring Profile, áp dụng vào project `online_learning_core`.

---

## 1. Spring Profile là gì

Cơ chế của Spring Boot cho phép **cùng 1 codebase chạy với nhiều bộ cấu hình/hành vi khác nhau** tuỳ theo môi trường (dev, test, prod...), mà không cần sửa code.

Không chỉ đổi giá trị property — profile còn có thể **bật/tắt cả bean, class cấu hình** qua annotation `@Profile("dev")`, `@Profile("prod")` (ví dụ: seed data giả ở dev, bean gửi email thật chỉ bật ở prod). Đây là điểm khác biệt quan trọng so với chỉ dùng biến môi trường.

## 2. Cách project này dùng profile

File cấu hình nằm ở `src/main/resources/`:

| File | Vai trò |
| :--- | :--- |
| `application.properties` | Cấu hình chung, mọi profile đều dùng — placeholder `${...}` đọc từ `.env` |
| `application-dev.properties` | Override cho dev: DB/Redis hard-code localhost, `show-sql=true`, Swagger bật |
| `application-prod.properties` | Override cho prod: DB/Redis bắt buộc lấy từ biến môi trường (không có default), `show-sql=false`, Swagger tắt mặc định |

**Quan trọng:** `application.properties` (không kèm profile) **không khai báo `spring.datasource`** → bắt buộc phải bật 1 trong 2 profile, nếu không app sẽ lỗi khi start vì thiếu cấu hình DB.

### Vì sao tách profile riêng thay vì gộp 1 file + biến môi trường hết?

- **An toàn bằng thiết kế**: `application-dev.properties` dùng `${REDIS_HOST:localhost}` (có default), còn `application-prod.properties` dùng `${REDIS_HOST}` (**không default**) → quên set biến ở prod sẽ làm app **fail ngay khi start**, thay vì âm thầm fallback về cấu hình dev (rất nguy hiểm, ví dụ lỡ chạy nhầm vào DB local).
- **Hành vi app là quyết định của team, không phải secret**: bật/tắt Swagger, log SQL... nên nằm trong code (review qua PR), khác với secret (`.env`) là thứ không ai review được vì bị gitignore.

→ `.env*` = secret/connection string khác theo **máy chạy**. `application-{profile}.properties` = hành vi app khác theo **loại môi trường**, commit vào git. Hai thứ bổ sung nhau, không thay thế nhau được.

## 3. Cách set profile đang active

Thứ tự ưu tiên (dưới thấp nhất, trên cao nhất — cái dưới override cái trên):

```
1. application.properties → spring.profiles.active=dev   (hiện đang comment, không dùng)
2. Biến môi trường SPRING_PROFILES_ACTIVE
3. Command-line arg:
   - mvn spring-boot:run -Dspring-boot.run.profiles=dev
   - java -jar app.jar --spring.profiles.active=prod
```

Project này **cố tình để trống dòng 1** (comment trong `application.properties`):
```properties
#spring.profiles.active=dev
```
để buộc người chạy phải **chủ động chọn profile mỗi lần** — tránh trường hợp quên truyền profile lúc deploy thật và vô tình chạy nhầm cấu hình dev.

## 4. Cách biết đang chạy profile nào

1. **Xem log lúc khởi động** (nhanh nhất) — Spring Boot luôn in:
   ```
   The following 1 profile is active: "dev"
   ```
2. **Test qua hành vi khác biệt** — mở Swagger UI (`/swagger-ui/index.html`): vào được → đang `dev` (hoặc prod có set `OPENAPI_SWAGGER_UI_ENABLED=true`); 404 → đang `prod` mặc định.
3. **Nhìn lại lệnh/cấu hình đã dùng để chạy**:

   | Cách chạy | Xem profile ở đâu |
   | :--- | :--- |
   | `mvn spring-boot:run -Dspring-boot.run.profiles=dev` | Ngay trong lệnh |
   | `java -jar app.jar --spring.profiles.active=prod` | Ngay trong lệnh |
   | Biến môi trường | `echo $env:SPRING_PROFILES_ACTIVE` (PowerShell) |
   | IntelliJ | Run Configuration → **Active profiles** |
   | Docker container | `docker exec <container> env | grep SPRING_PROFILES_ACTIVE`, hoặc xem block `environment:` trong `docker-compose.local.yaml` (hiện hard-code `prod` cho service `app`) |

   Không có `spring-boot-starter-actuator` trong project nên không tra được qua `/actuator/env` lúc runtime — muốn tra runtime thì cần thêm dependency này.

## 5. Liên quan đến `.env.development` / `.env.production`

Profile và file `.env` là 2 trục độc lập, kết hợp với nhau:
- Profile (`dev`/`prod`) quyết định **cấu trúc property nào được dùng** (có default hay không, bật/tắt gì).
- `.env.development`/`.env.production` cung cấp **giá trị thật** cho các placeholder `${...}` trong file profile đang active.

Ví dụ chạy prod cho đúng cả 2 trục:
```powershell
./scripts/use-env.ps1 -Service online_learning_core -Env production   # chọn giá trị
java -jar app.jar --spring.profiles.active=prod                       # chọn hành vi
```
