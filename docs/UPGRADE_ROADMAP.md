# Lộ trình nâng cấp Online Learning Platform

## Mục tiêu

Biến dự án từ một nền tảng CRUD quản lý khóa học thành một hệ thống học trực tuyến có các bài toán production thực tế:

- Xử lý thanh toán đáng tin cậy.
- Kiến trúc event-driven với Kafka.
- Xử lý video bất đồng bộ bằng FFmpeg.
- Phát video adaptive streaming qua HLS.
- Upload file lớn trực tiếp lên object storage.
- Retry, idempotency, dead-letter queue.
- Observability và đo lường hiệu năng.

Sau khi hoàn thành, có thể mô tả dự án là:

> Nền tảng học trực tuyến event-driven, có workflow thanh toán đáng tin cậy, xử lý video bất đồng bộ, phát video adaptive, lưu trữ object storage và observability.

---

## Hướng ưu tiên

### 1. Payment workflow đáng tin cậy

Hiện tại dự án đã tích hợp SePay (VietQR + webhook đối soát). Cần nâng cấp phần thanh toán để xử lý các trường hợp webhook trùng, frontend bị đóng sau khi thanh toán và request retry.

#### Payment state machine

```text
CREATED -> PENDING -> PAID
                  -> FAILED
                  -> EXPIRED
PAID -> REFUNDED
```

#### Yêu cầu triển khai

- Xác thực chữ ký webhook.
- Kiểm tra amount và order ID.
- Idempotent webhook handler.
- Unique constraint cho `providerTransactionId`.
- Không tạo enrollment trùng.
- Xử lý webhook đến nhiều lần.
- Xử lý trường hợp webhook đến trước redirect frontend.
- Lưu lịch sử chuyển trạng thái payment.
- Có API kiểm tra lại trạng thái payment.

#### Luồng đề xuất

```text
User tạo order
    ↓
Payment = PENDING
    ↓
User quét mã VietQR và chuyển khoản
    ↓
SePay gửi webhook
    ↓
Validate signature + amount + order
    ↓
Payment = PAID
    ↓
Tạo enrollment một cách idempotent
    ↓
Publish EnrollmentPaidEvent
```

#### Câu hỏi phỏng vấn có thể trả lời

- Nếu user thanh toán xong nhưng đóng trình duyệt thì sao?
- Nếu webhook được gửi 3 lần thì enrollment có bị tạo 3 lần không?
- Nếu frontend báo thành công nhưng webhook chưa đến thì trạng thái nào được tin cậy?
- Làm thế nào để chống race condition khi hai request cùng đăng ký một khóa học?

---

### 2. Transactional Outbox với Kafka

Không publish Kafka trực tiếp trong transaction nghiệp vụ theo kiểu:

```text
DB commit
Kafka publish
```

Vì database có thể commit thành công nhưng Kafka lại lỗi, dẫn đến trạng thái không nhất quán.

#### Thiết kế

```text
Database transaction:
    payment = PAID
    enrollment = CREATED
    outbox_event = PENDING

Outbox publisher:
    đọc các event PENDING
    publish Kafka
    đánh dấu event = SENT
```

#### Bảng `outbox_event` đề xuất

```text
id
aggregate_type
aggregate_id
event_type
payload
status
retry_count
last_error
created_at
published_at
```

#### Yêu cầu triển khai

- Tạo outbox event cùng transaction với payment/enrollment.
- Publisher chạy định kỳ hoặc dùng polling publisher.
- Retry với exponential backoff.
- Không mất event nếu Kafka tạm thời unavailable.
- Có trạng thái `PENDING`, `PROCESSING`, `SENT`, `FAILED`.
- Có cơ chế reclaim event bị kẹt ở `PROCESSING`.
- Idempotent consumer bằng `eventId`.
- Retry topic và dead-letter topic.

#### Câu hỏi phỏng vấn có thể trả lời

> Em không publish Kafka trực tiếp trong transaction nghiệp vụ vì nếu database commit thành công nhưng Kafka fail thì hệ thống sẽ inconsistent. Em dùng transactional outbox để lưu event trong cùng transaction, sau đó publisher retry việc gửi event độc lập.

---

### 3. Video processing pipeline bằng FFmpeg + HLS

Đây là tính năng khó và tạo nhiều điểm thảo luận nhất khi phỏng vấn.

#### Luồng tổng quát

```text
Instructor tạo upload session
    ↓
Frontend upload trực tiếp từng part lên S3/R2
    ↓
Hoàn tất multipart upload
    ↓
Tạo VideoProcessingJob
    ↓
Publish VideoUploadedEvent vào Kafka
    ↓
Video worker nhận job
    ↓
FFmpeg transcode thành nhiều độ phân giải
    ↓
Tạo HLS playlist và segments
    ↓
Upload kết quả lên S3/R2
    ↓
Cập nhật video = READY
    ↓
Thông báo realtime cho instructor
```

#### Trạng thái video/job

```text
CREATED
UPLOADING
UPLOADED
QUEUED
PROCESSING
READY
FAILED
CANCELLED
```

#### Thông tin nên lưu cho processing job

```text
id
video_id
status
progress
retry_count
last_error
worker_id
started_at
completed_at
created_at
```

#### HLS output

```text
master.m3u8
360p/index.m3u8
360p/segment-001.ts
720p/index.m3u8
720p/segment-001.ts
1080p/index.m3u8
1080p/segment-001.ts
```

#### Yêu cầu triển khai

- Không chạy FFmpeg trong request thread của API chính.
- Tạo video processing service/worker riêng.
- Kafka điều phối processing job.
- Có retry khi worker crash hoặc FFmpeg lỗi.
- Có thể cancel job.
- Có giới hạn số job xử lý đồng thời.
- Có progress tracking.
- Có dead-letter job để admin retry thủ công.
- Job phải idempotent, tránh transcode trùng.
- Cleanup file tạm sau khi job thành công hoặc thất bại.
- Kiểm tra định dạng, kích thước và thời lượng video.

#### Câu hỏi phỏng vấn có thể trả lời

- Nếu worker crash giữa lúc FFmpeg đang chạy thì sao?
- Nếu event Kafka bị gửi trùng thì transcode có chạy hai lần không?
- Nếu upload S3 thành công nhưng database update thất bại thì xử lý thế nào?
- Làm sao giới hạn tài nguyên CPU/RAM khi nhiều instructor upload video cùng lúc?
- Tại sao không để API server chạy FFmpeg trực tiếp?

---

### 4. Resumable/multipart upload

Video lớn không nên đi qua backend API. Backend chỉ tạo upload session và presigned URL; frontend upload trực tiếp lên S3/R2.

#### `UploadSession` đề xuất

```text
id
user_id
object_key
upload_id
total_parts
uploaded_parts
status
expires_at
created_at
completed_at
```

#### API đề xuất

```text
POST /videos/upload-sessions
POST /videos/upload-sessions/{id}/parts/{partNumber}/url
POST /videos/upload-sessions/{id}/complete
DELETE /videos/upload-sessions/{id}
GET /videos/upload-sessions/{id}
```

#### Yêu cầu triển khai

- Upload song song nhiều part.
- Resume khi mạng mất.
- Checksum từng part.
- Abort session hết hạn.
- Scheduled cleanup các upload session cũ.
- Không để presigned URL tồn tại quá lâu.

---

### 5. Signed URL và bảo vệ video

Không lưu URL cố định hoặc để bucket video public.

Nên lưu `storageKey`, sau đó cấp signed URL ngắn hạn khi học viên có quyền xem.

#### Khi học viên mở bài học

```text
Client yêu cầu video
    ↓
API kiểm tra user đã đăng ký khóa học chưa
    ↓
Kiểm tra video đã READY chưa
    ↓
Tạo signed URL thời hạn ngắn
    ↓
Client tải HLS manifest và segments
```

#### Yêu cầu bảo mật

- Bucket private.
- Signed URL có thời hạn, ví dụ 10 phút.
- Kiểm tra enrollment trước khi cấp URL.
- Không cho truy cập video draft/unpublished.
- Có thể ký riêng manifest và segment nếu storage/provider hỗ trợ.
- Rate limit endpoint cấp signed URL.

---

## Các hướng mở rộng tiếp theo

### 6. Realtime classroom

Dùng WebSocket cho:

- Chat trong khóa học.
- Discussion theo từng bài học.
- Instructor Q&A.
- Notification realtime.
- Online presence.

Khi chạy nhiều backend instance, dùng Redis Pub/Sub để đồng bộ message giữa các instance.

Message nên có:

```text
messageId
conversationId
senderId
sequenceNumber
createdAt
```

Các vấn đề cần xử lý:

- Reconnect.
- Message ordering.
- Duplicate message.
- Pagination lịch sử chat.
- Kiểm tra quyền truy cập room.
- Đồng bộ WebSocket giữa nhiều instance.

### 7. Recommendation system

Bắt đầu bằng content-based recommendation, chưa cần dùng AI/LLM ngay.

Có thể tính điểm dựa trên:

- Category similarity.
- Level similarity.
- Lịch sử xem.
- Khóa học đã đăng ký.
- Rating.
- Completion rate.
- Độ mới của khóa học.

Ví dụ:

```text
score =
  0.35 * categorySimilarity
+ 0.25 * levelSimilarity
+ 0.20 * enrollmentPopularity
+ 0.10 * completionRate
+ 0.10 * freshness
```

Sau đó mới mở rộng sang collaborative filtering hoặc batch recommendation job.

---

## Observability và reliability

Đây là phần giúp dự án có chất lượng production thay vì chỉ có tính năng.

### Nên bổ sung

- Correlation ID.
- Structured logging.
- OpenTelemetry.
- Prometheus.
- Grafana.
- Distributed tracing.
- Health check.
- Circuit breaker.
- Rate limiting.
- Centralized error tracking.

### Metric quan trọng

```text
payment_success_rate
payment_webhook_duplicate_total
video_processing_duration
video_processing_failure_total
kafka_consumer_lag
email_delivery_failure_total
api_latency_p95
outbox_pending_event_total
```

### Trace mẫu

```text
Frontend
  ↓ traceId
API Gateway
  ↓
Payment Service
  ↓
PostgreSQL
  ↓
Kafka
  ↓
Notification Service
  ↓
Email Provider
```

Mục tiêu là khi email không gửi được, có thể truy ngược toàn bộ flow từ payment đến notification.

---

## Lộ trình triển khai đề xuất

### Phase 1 — Payment reliability

- Payment state machine.
- Webhook signature validation.
- Idempotency.
- Unique constraints.
- Enrollment transaction.
- Test duplicate webhook.
- Test webhook đến nhiều lần.

### Phase 2 — Transactional outbox và Kafka reliability

- Outbox table.
- Outbox publisher.
- Retry với backoff.
- Retry topic.
- Dead-letter topic.
- Event ID.
- Idempotent consumers.

### Phase 3 — Video processing pipeline

- Multipart upload.
- Upload session.
- Video processing job.
- Worker service.
- FFmpeg.
- HLS.
- Progress tracking.
- Retry/cancel.
- Signed URL.

### Phase 4 — Observability

- Correlation ID.
- Structured logging.
- Prometheus.
- Grafana.
- Distributed tracing.
- Load test bằng k6 hoặc JMeter.

### Phase 5 — Chọn một hướng mở rộng

Chọn một trong hai:

- Realtime classroom.
- Recommendation system.

Không nên làm cả hai cùng lúc nếu chưa hoàn thiện các phase nền tảng.

---

## Kiến trúc mục tiêu

```text
                    ┌─────────────────┐
                    │  React Client   │
                    └────────┬────────┘
                             │
                    ┌────────▼────────┐
                    │ API / Gateway   │
                    └────────┬────────┘
                             │
       ┌─────────────────────┼─────────────────────┐
       │                     │                     │
┌──────▼──────┐       ┌──────▼──────┐       ┌──────▼──────┐
│ Course/Auth │       │ Payment     │       │ Realtime    │
│ Service     │       │ Workflow    │       │ Service     │
└──────┬──────┘       └──────┬──────┘       └──────┬──────┘
       │                     │                     │
       └─────────────────────┼─────────────────────┘
                             │
                    ┌────────▼────────┐
                    │ Kafka           │
                    └───┬─────────┬───┘
                        │         │
             ┌──────────▼──┐  ┌──▼─────────────┐
             │ Video Worker │  │ Notification   │
             │ + FFmpeg     │  │ Service       │
             └──────┬───────┘  └───────────────┘
                    │
             ┌──────▼───────┐
             │ S3 / R2 + HLS│
             └──────────────┘

PostgreSQL + Redis + Outbox + Prometheus + Grafana
```

---

## Câu giới thiệu dự án khi phỏng vấn

> Em xây dựng một nền tảng học trực tuyến theo hướng event-driven. Thách thức lớn nhất không phải CRUD mà là đảm bảo tính nhất quán giữa thanh toán, enrollment và notification. Em dùng payment state machine, idempotent webhook và transactional outbox để tránh ghi nhận thanh toán hoặc phát event trùng. Ngoài ra, video không đi qua API server mà được upload trực tiếp lên object storage, sau đó Kafka điều phối worker FFmpeg để transcode sang HLS nhiều độ phân giải. Các job có retry, dead-letter queue và trạng thái rõ ràng để xử lý khi worker bị crash.

---

## Tiêu chí hoàn thành để đưa vào CV

Chỉ ghi các mục đã triển khai và đo lường thực tế:

- [ ] Payment webhook idempotency.
- [ ] Transactional outbox.
- [ ] Kafka retry và dead-letter topic.
- [ ] Multipart upload.
- [ ] Video worker với FFmpeg.
- [ ] HLS adaptive streaming.
- [ ] Signed URL cho video private.
- [ ] Progress tracking cho video job.
- [ ] Prometheus/Grafana dashboard.
- [ ] Distributed tracing.
- [ ] Load test và số liệu p95.
- [ ] Integration test cho failure cases.

Không nên ghi các tính năng chưa hoàn thành hoặc chưa có số liệu kiểm chứng.
