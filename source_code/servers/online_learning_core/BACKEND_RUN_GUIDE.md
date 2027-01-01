# Hướng dẫn chạy dự án Backend Online Learning (Spring Boot)

Tài liệu này hướng dẫn chi tiết cách cài đặt và chạy **online_learning_core** (API chính, port `8080`, context-path `/online_learning`).

## 1. Yêu cầu hệ thống

| Công cụ | Phiên bản | Ghi chú |
| :--- | :--- | :--- |
| JDK | **21** | Theo `java.version` trong `pom.xml` |
| Maven | 3.8+ | Dùng `mvnw`/`mvnw.cmd` trong repo cũng được |
| Docker + Docker Compose | mới | Chạy PostgreSQL, Redis, Kafka (bước 2) |
| FFmpeg (ffprobe) | bắt buộc | Lấy thời lượng video — bước 3 |

## 2. Khởi động hạ tầng bằng Docker Compose

Tất cả hạ tầng phụ (PostgreSQL, Redis, Kafka, Kafka UI) được chạy từ file `docker-compose.yaml` **cùng thư mục với dự án này** (`source_code/servers/online_learning_core/`):

```bash
cd source_code/servers/online_learning_core
docker compose up -d
```

| Service | Port | Thông tin |
| :--- | :--- | :--- |
| PostgreSQL 14 | 5432 | user `root` / pass `12345` / db `online_learning_db` (tự tạo, kèm volume `pgdata`) |
| Redis 7 | 6379 | JWT blacklist & cache (`appendonly yes`) |
| Kafka (Confluent 7.4) | 9092 | Broker sự kiện, kèm Zookeeper |
| Kafka UI | 8090 | Xem topic tại `http://localhost:8090` |

Kiểm tra bằng `docker compose ps` — tất cả service phải ở trạng thái `Up`.

> Schema database **không cần chạy SQL thủ công**: project dùng Flyway (`src/main/resources/db/migration/V1__init.sql` ...), tự migration khi backend khởi động lần đầu.

## 3. Cài đặt & cấu hình FFmpeg

Dự án cần **ffprobe** (thành phần của FFmpeg) để xử lý video (lấy thời lượng, metadata).

1. Tải bộ FFmpeg build Windows (ví dụ: `ffmpeg-master-latest-win64-gpl-shared`), giải nén vào một vị trí cố định (VD `D:\download\ffmpeg-master-latest-win64-gpl-shared`).
2. Trong `src/main/resources/application.properties`, sửa `ffmpeg.path` trỏ đúng tới `ffprobe.exe` trên máy bạn:

```properties
ffmpeg.path=D:\\download\\ffmpeg-master-latest-win64-gpl-shared\\bin\\ffprobe.exe
```

Kiểm tra nhanh: chạy `ffprobe -version` trong terminal (thêm thư mục `bin` của FFmpeg vào PATH).

## 4. Cấu hình môi trường (`.env.development` / `.env.production`)

File `application.properties` đọc các biến cấu hình qua placeholder `${...}`, nhưng Spring Boot chỉ nạp đúng 1 file tên cố định là `.env`. Dự án tách theo môi trường bằng 2 file, và dùng script `scripts/use-env.ps1` (Windows/PowerShell) hoặc `scripts/use-env.sh` (Git Bash/WSL/Linux/Mac) để copy file đúng môi trường thành `.env` trước khi chạy:

1. Copy file `.env.example` → `.env.development` (cả 2 đều nằm trong `online_learning_core/`; `.env.development`/`.env.production` đã gitignore, chỉ `.env.example` có trong repo).
2. Chạy (từ thư mục gốc repo) để tạo `.env` từ `.env.development`:
   ```powershell
   ./scripts/use-env.ps1 -Service online_learning_core -Env development
   ```
   hoặc trên bash:
   ```bash
   ./scripts/use-env.sh online_learning_core development
   ```
3. Điền tối thiểu các biến sau trong `.env.development` (giá trị mẫu cho local, chỉ cần rà soát lại):

| Biến | Giá trị chạy local với docker-compose |
| :--- | :--- |
| `JWT_SIGNER_KEY` | Chuỗi secret ≥ 32 ký tự (mẫu trong repo dùng được cho dev) |
| `SEPAY_*` | Cấu hình tài khoản/API key SePay dùng cho webhook đối soát |
| `STORAGE_PROVIDER` | `aws` hoặc `r2` — đi kèm `AWS_*` / `R2_*` tương ứng |
| `FRONTEND_URL` | `http://localhost:3000` |
| `REDIS_HOST`, `REDIS_PORT` | `localhost`, `6379` |
| `DB_URL` | `jdbc:postgresql://localhost:5432/online_learning_db` |
| `DB_USERNAME`, `DB_PASSWORD` | `root`, `12345` |

> Mẹo: cả profile `dev` và `prod` đều **bắt buộc** đọc `DB_URL`/`DB_USERNAME`/`DB_PASSWORD` từ `.env` (không có fallback) — thiếu là app không start được. `.env.development` đã có sẵn giá trị mẫu khớp `docker-compose.yaml` (`root`/`12345`/`online_learning_db`), chỉ cần rà soát lại. Redis/OpenAPI dev dùng default của `application.properties` (`localhost`/`6379`, enabled). **Luôn bật profile `dev` hoặc `prod`; chạy không có profile sẽ không có cấu hình `spring.datasource`.**
>
> - `dev`: cần `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (mẫu sẵn khớp docker-compose); Redis dùng default local.
> - `prod`: bắt buộc phải có `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `REDIS_HOST`, `REDIS_PORT` (không có fallback).

## 5. Cài đặt dependencies

```bash
cd source_code/servers/online_learning_core
mvn clean install
```

## 6. Chạy dự án

### Cách 1: Dòng lệnh (Terminal)

Tạo file `.env` đúng môi trường rồi chạy (PowerShell, từ thư mục gốc repo):

```powershell
./scripts/use-env.ps1 -Service online_learning_core -Env development
cd source_code/servers/online_learning_core
mvn spring-boot:run -Dspring-boot.run.profiles=dev
```

Chạy jar (production — dùng `.env.production` thay vì `.env.development`):

```powershell
./scripts/use-env.ps1 -Service online_learning_core -Env production
cd source_code/servers/online_learning_core
mvn clean package -DskipTests
java -jar target/online_learning-0.0.1-SNAPSHOT.jar --spring.profiles.active=prod
```

### Cách 2: IDE (IntelliJ / Android Studio)

1. Mở Main Class: `src/main/java/com/vitube/online_learning/OnlineLearningApplication.java`.
2. Thêm **Active profiles**: `dev` (Run Configuration → Active profiles).
3. Chạy `./scripts/use-env.ps1 -Service online_learning_core -Env development` trước, hoặc dùng plugin **EnvFile** trỏ tới `.env.development`, hoặc paste từng `KEY=VALUE` vào **Environment variables**.
4. Nhấn **Run**.

### Cách 3 (tuỳ chọn): các microservice khác

| Service | Thư mục | Port | Ghi chú |
| :--- | :--- | :--- | :--- |
| Eureka | `source_code/servers/eureka-server` | 8761 | Chạy trước backend nếu muốn dùng service discovery (backend là Eureka client) |
| Notification | `source_code/servers/services/notification` | 8081 | Consumer Kafka gửi email; cần đặt thêm `SPRING_MAIL_USERNAME` / `SPRING_MAIL_PASSWORD` (Gmail + app password) |

```bash
cd source_code/servers/eureka-server
mvn spring-boot:run
```

## 7. Kiểm tra nhanh

- Backend: `http://localhost:8080/online_learning`
- Swagger UI: `http://localhost:8080/online_learning/swagger-ui/index.html`
- Kafka UI: `http://localhost:8090`

## 8. Test & Troubleshooting

```bash
# Test context (profile test, Flyway tắt; H2 được khai báo trong pom.xml)
mvn test
```

| Lỗi | Nguyên nhân & khắc phục |
| :--- | :--- |
| `IOException: Cannot run program "..."` | Sai đường dẫn `ffmpeg.path` (bước 3) |
| `Port 8080 was already in use` | Cổng 8080 bận — tắt tiến trình khác hoặc đổi `server.port` |
| `Access denied for user` | Sai user/pass PostgreSQL — đối chiếu với docker-compose (`root`/`12345`) |
| Backend chờ Eureka / không register được | Chạy `eureka-server` (port 8761) trước, hoặc bỏ qua nếu không cần discovery |
| Flyway báo lỗi migration | Thường do DB cũ không khớp lịch sử — xoá volume `pgdata` và tạo lại (chỉ dev): `docker compose down -v && docker compose up -d` |
| `jwt.signerKey` rỗng / auth lỗi | Chưa chạy `scripts/use-env.ps1` để tạo `.env` — `JWT_SIGNER_KEY` bắt buộc có giá trị |
