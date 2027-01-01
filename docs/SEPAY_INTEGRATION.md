# Hướng dẫn tích hợp thanh toán qua SePay (VietQR + Webhook đối soát)

Tài liệu này hướng dẫn tích hợp **SePay** (sepay.vn) — dịch vụ tự động đối soát giao dịch chuyển khoản ngân hàng — vào luồng mua khóa học của dự án (thay thế hoàn toàn cổng thanh toán ZaloPay trước đây). SePay **không** có API "tạo đơn hàng": bạn tự tạo mã VietQR chứa nội dung chuyển khoản duy nhất, còn SePay chỉ theo dõi tài khoản ngân hàng đã liên kết và **gọi Webhook về server của bạn** khi có tiền vào khớp nội dung đó.

> [!NOTE]
> SePay **có** môi trường test riêng biệt gọi là **Test mode** (bật trong sidebar `my.sepay.vn`, có banner cảnh báo "dữ liệu không ảnh hưởng tài khoản Live"). Trong Test mode bạn tạo tài khoản ngân hàng/VA/webhook/API token riêng và dùng tính năng **Mô phỏng giao dịch** (hoặc CLI `sepay sandbox simulate`) để bắn giao dịch + webhook giả lập mà **không cần chuyển khoản thật**. Xem chi tiết ở mục 6.

---

## 1. Thiết lập trên SePay Dashboard

1. Đăng ký tài khoản tại **https://my.sepay.vn**
2. **Liên kết ngân hàng (Connect Bank):** vào **Công ty / Ngân hàng** → thêm tài khoản ngân hàng nhận tiền (SePay hỗ trợ realtime qua Open API cho một số ngân hàng, hoặc qua ứng dụng đọc SMS Banking/Email Banking cho các ngân hàng còn lại).
3. Vào **Cấu hình → Webhooks** → tạo Webhook mới:
   - **URL nhận thông báo:** `https://<domain-hoặc-ngrok>/api/payments/sepay/callback`
   - **Loại cấu hình mẫu:** chọn "Mẫu cấu hình đầy đủ (Toàn bộ biến)" hoặc tối thiểu "Chỉ giao dịch tiền vào".
   - **API Key (Authorization token):** SePay tự sinh, hoặc bạn tự đặt. Đây là giá trị SePay sẽ gắn vào header `Authorization: Apikey <token>` của mỗi request webhook — server bạn dùng giá trị này để **xác thực chính SePay** (không phải HMAC như ZaloPay).
4. (Tuỳ chọn) Lấy **VietQR Bank code / Số tài khoản** để tự sinh QR, hoặc dùng luôn API sinh ảnh QR có sẵn của SePay/VietQR (mục 3).

---

## 2. Luồng thanh toán tổng quan (Payment Flow)

```mermaid
sequenceDiagram
    actor User as Người dùng (Client)
    participant FE as Frontend (React)
    participant BE as Backend (Spring Boot)
    participant QR as VietQR/SePay QR Service
    participant Bank as Ngân hàng
    participant SePay as SePay (giám sát TK)

    User->>FE: Chọn khóa học & bấm Thanh toán chuyển khoản
    FE->>BE: POST /api/payments/sepay/create-order (courseId)
    BE->>BE: Sinh orderCode duy nhất (vd DH + orderId) & lưu đơn hàng PENDING
    BE-->>FE: Trả về ảnh QR (url) + số tiền + nội dung CK + orderCode
    FE->>User: Hiển thị mã VietQR để quét
    User->>Bank: Mở app ngân hàng, quét QR, chuyển khoản
    Bank->>SePay: Ngân hàng phát sinh giao dịch vào TK đã liên kết
    SePay->>BE: POST /api/payments/sepay/callback (kèm Authorization header)
    BE->>BE: Xác thực Authorization, match nội dung/orderCode & amount
    BE->>BE: Cập nhật đơn hàng → PAID, ghi nhận Register
    BE-->>SePay: HTTP 200 { "success": true }
    FE->>BE: (song song) Poll GET /api/payments/sepay/status/{orderCode}
    BE-->>FE: status = PAID → chuyển sang trang khóa học
```

Điểm khác biệt cốt lõi so với ZaloPay:
- **Không có bước "create order" gửi sang bên thứ 3** — backend tự sinh QR và chủ động chờ webhook.
- **Không có `redirecturl`** vì người dùng không rời khỏi app để thanh toán (ở lại trang, quét QR bằng app ngân hàng riêng).
- Vì không có callback tức thì đảm bảo 100%, **Frontend nên poll trạng thái đơn hàng** định kỳ (hoặc dùng WebSocket — dự án đã có `WebSocketConfig`) để tự động chuyển trang khi thany toán xong, thay vì chờ redirect.

---

## 3. Sinh mã VietQR hiển thị cho người dùng

Dùng endpoint ảnh QR công khai của SePay (không cần ký API Key):

```
https://qr.sepay.vn/img?acc={SO_TAI_KHOAN}&bank={MA_NGAN_HANG}&amount={SO_TIEN}&des={NOI_DUNG_CK}&template=compact
```

| Tham số | Mô tả |
| :--- | :--- |
| `acc` | Số tài khoản ngân hàng đã liên kết trên SePay. |
| `bank` | Mã ngân hàng (BIN hoặc tên viết tắt, vd `MBBank`, `VCB`, `TCB`...). |
| `amount` | Số tiền cần thanh toán (VND, không thập phân). |
| `des` | Nội dung chuyển khoản — **phải chứa `orderCode` duy nhất** để đối soát (SePay trả về trường `code` nếu khớp pattern cấu hình sẵn trong dashboard, mục "Tiền tố giao dịch"). |
| `template` | `compact` / `compact2` / `qronly` — kiểu hiển thị QR. |

> [!IMPORTANT]
> Cấu hình **"Tiền tố nhận diện mã đơn hàng"** trong SePay Dashboard (ví dụ tiền tố `DH`) để trường `code` trong webhook tự động tách ra từ `content`. Nếu không cấu hình, bạn phải tự parse chuỗi `content` thô bằng regex khi nhận webhook.

Ví dụ nội dung chuyển khoản: `DH{orderId}` → người dùng chuyển khoản với nội dung `DH a1b2c3`, SePay trả về `code = "DHa1b2c3"` trong webhook.

---

## 4. Webhook — Thông báo giao dịch từ SePay

### 4.1. Request SePay gửi đến server

```
POST /api/payments/sepay/callback
Authorization: Apikey <API_KEY_da_cau_hinh_tren_dashboard>
Content-Type: application/json
```

```json
{
  "id": 92704,
  "gateway": "MBBank",
  "transactionDate": "2027-01-01 10:23:45",
  "accountNumber": "0123456789",
  "subAccount": null,
  "code": "DHa1b2c3",
  "content": "CHUYEN TIEN DHa1b2c3 NGUYEN VAN A",
  "transferType": "in",
  "description": "BankAPINotify DHa1b2c3",
  "transferAmount": 199000,
  "referenceCode": "FT25001XXXXX",
  "accumulated": 15320000
}
```

| Trường | Ý nghĩa |
| :--- | :--- |
| `transferType` | `"in"` = tiền vào (quan tâm), `"out"` = tiền ra (bỏ qua). |
| `code` | Mã đơn hàng SePay tự tách được theo tiền tố đã cấu hình (có thể `null` nếu không khớp pattern). |
| `content` | Nội dung chuyển khoản gốc, ngân hàng có thể viết hoa không dấu và cắt bớt ký tự — **luôn dùng làm fallback** khi `code` null. |
| `transferAmount` | Số tiền thực nhận — **phải đối chiếu đúng bằng số tiền đơn hàng**, không chỉ dựa vào nội dung. |
| `referenceCode` | Mã tham chiếu giao dịch ngân hàng, dùng để chống xử lý trùng (idempotency key). |

### 4.2. Xác thực request (thay cho chữ ký `mac` của ZaloPay)

SePay không ký HMAC vào payload; thay vào đó xác thực qua header `Authorization`:

```java
String expected = "Apikey " + sepayApiKey; // so sánh đầy đủ chuỗi
String actual = request.getHeader("Authorization");
if (!expected.equals(actual)) {
    return ResponseEntity.status(401).body(Map.of("success", false));
}
```

### 4.3. Response bắt buộc trả về

- **Thành công** (HTTP `200`):
  ```json
  { "success": true }
  ```
- **Thất bại / không khớp đơn hàng:** vẫn nên trả **HTTP 200** với `"success": false` để SePay không lặp lại retry vô hạn cho giao dịch không liên quan (ví dụ tiền vào không phải đơn hàng nào) — chỉ trả lỗi `4xx/5xx` khi thực sự là lỗi hệ thống cần SePay **retry**.

---

## 5. Mẫu code minh họa (Java Spring Boot — đã triển khai trong `SePayController`/`SePayServiceImpl`)

### 5.1. Cấu hình (`application.yaml`)

```yaml
sepay:
  api-key: ${SEPAY_API_KEY}          # đặt trên dashboard SePay > Webhooks
  account-number: ${SEPAY_ACCOUNT_NUMBER}
  bank-code: ${SEPAY_BANK_CODE}      # vd: MBBank
  qr-base-url: https://qr.sepay.vn/img
  order-code-prefix: DH
```

### 5.2. Controller

```java
@Slf4j
@RestController
@RequestMapping("/sepay")
@RequiredArgsConstructor
public class SePayController {

    private final SePayService sePayService;

    @Value("${sepay.api-key}")
    private String API_KEY;

    @PostMapping("/create-order")
    public ResponseEntity<?> createOrder(@RequestParam String courseId) {
        return ResponseEntity.ok(sePayService.createOrder(courseId));
    }

    @PostMapping("/callback")
    public ResponseEntity<Map<String, Object>> handleCallback(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody SePayWebhookPayload payload) {

        if (!("Apikey " + API_KEY).equals(authHeader)) {
            return ResponseEntity.status(401).body(Map.of("success", false));
        }

        boolean handled = sePayService.handleIncomingTransfer(payload);
        return ResponseEntity.ok(Map.of("success", handled));
    }

    @GetMapping("/status/{orderCode}")
    public ResponseEntity<?> getStatus(@PathVariable String orderCode) {
        return ResponseEntity.ok(sePayService.getOrderStatus(orderCode));
    }
}
```

### 5.3. Service — xử lý webhook & đối soát

```java
@Service
@RequiredArgsConstructor
@Slf4j
public class SePayServiceImpl implements SePayService {

    private final CourseRepository courseRepository;
    private final UserService userService;
    private final RegisterService registerService;
    private final PendingOrderRepository pendingOrderRepository; // đơn hàng PENDING/PAID

    @Value("${sepay.account-number}")
    private String ACCOUNT_NUMBER;
    @Value("${sepay.bank-code}")
    private String BANK_CODE;
    @Value("${sepay.qr-base-url}")
    private String QR_BASE_URL;
    @Value("${sepay.order-code-prefix}")
    private String PREFIX;

    public ApiResponse<?> createOrder(String courseId) {
        User currentUser = userService.getCurrentUser();
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND));

        String orderCode = PREFIX + UUID.randomUUID().toString().substring(0, 8);

        PendingOrder order = PendingOrder.builder()
                .orderCode(orderCode)
                .courseId(courseId)
                .userEmail(currentUser.getEmail())
                .amount(course.getNewPrice())
                .status("PENDING")
                .createdAt(LocalDateTime.now())
                .build();
        pendingOrderRepository.save(order);

        String qrUrl = UriComponentsBuilder.fromHttpUrl(QR_BASE_URL)
                .queryParam("acc", ACCOUNT_NUMBER)
                .queryParam("bank", BANK_CODE)
                .queryParam("amount", course.getNewPrice().toBigInteger())
                .queryParam("des", orderCode)
                .queryParam("template", "compact")
                .build()
                .toUriString();

        return ApiResponse.builder()
                .status(1000)
                .data(Map.of("qrUrl", qrUrl, "orderCode", orderCode, "amount", course.getNewPrice()))
                .build();
    }

    public boolean handleIncomingTransfer(SePayWebhookPayload payload) {
        if (!"in".equals(payload.getTransferType())) {
            return true; // bỏ qua giao dịch tiền ra, vẫn ack 200
        }

        // referenceCode dùng để chống xử lý trùng nếu SePay gửi lại webhook
        if (pendingOrderRepository.existsByReferenceCode(payload.getReferenceCode())) {
            return true;
        }

        String orderCode = extractOrderCode(payload); // ưu tiên payload.getCode(), fallback regex trên content
        PendingOrder order = pendingOrderRepository.findByOrderCodeAndStatus(orderCode, "PENDING")
                .orElse(null);

        if (order == null) {
            log.warn("SePay webhook: không tìm thấy đơn hàng PENDING khớp orderCode={}", orderCode);
            return false;
        }

        if (order.getAmount().compareTo(BigDecimal.valueOf(payload.getTransferAmount())) != 0) {
            log.warn("SePay webhook: sai số tiền. orderCode={}, expected={}, actual={}",
                    orderCode, order.getAmount(), payload.getTransferAmount());
            return false;
        }

        order.setStatus("PAID");
        order.setReferenceCode(payload.getReferenceCode());
        pendingOrderRepository.save(order);

        registerService.createRegisterData(RegisterDTO.builder()
                .courseId(order.getCourseId())
                .studentEmail(order.getUserEmail())
                .price(order.getAmount())
                .build());

        return true;
    }

    private String extractOrderCode(SePayWebhookPayload payload) {
        if (payload.getCode() != null && !payload.getCode().isBlank()) {
            return payload.getCode();
        }
        Matcher m = Pattern.compile(PREFIX + "[A-Za-z0-9]+").matcher(payload.getContent());
        return m.find() ? m.group() : null;
    }
}
```

> Lưu ý: cần một bảng/entity `PendingOrder` (hoặc tái dùng bảng `Register` với cột `status`) để lưu đơn hàng ở trạng thái `PENDING` trước khi có tiền vào — khác với ZaloPay, nơi `Register` chỉ được tạo **sau khi** callback thành công vì ZaloPay đã giữ trạng thái đơn hàng hộ bạn.

---

## 6. Kiểm thử (Testing) — SePay Test mode

SePay có môi trường test tách biệt hoàn toàn với Live, gọi là **Test mode** (không dùng chung tên "sandbox" nhưng cùng bản chất): mọi tài khoản ngân hàng, VA, webhook, API token tạo trong Test mode đều cách ly dữ liệu — không đụng tiền thật, không lẫn webhook sang Live.

### 6.1. Bật Test mode & tạo tài nguyên test

1. Vào `my.sepay.vn` → sidebar chọn **Test mode** (icon ống nghiệm) hoặc `Ctrl/Cmd K` gõ "Test mode" → bật lên (có banner vàng xác nhận). Quay lại Live bằng nút **← Back to Live**.
2. Trong Test mode, tạo **tài khoản ngân hàng test**: chọn "Tạo thủ công" hoặc "Sao chép từ LIVE".
3. Tạo **Webhook test**: Tích hợp Webhook → Thêm webhook → chọn phương thức gửi:
   - **Gửi tới URL của tôi** — cần URL public (SSL không bị bắt buộc hợp lệ trong Test mode, nhưng `localhost`/IP nội bộ vẫn bị từ chối → vẫn cần `ngrok`/Cloudflare Tunnel cho phương thức này).
   - **Nhận qua SePay CLI** — forward thẳng webhook về `localhost`, **không cần** expose public URL.

### 6.2. Giả lập giao dịch chuyển khoản (không cần chuyển khoản thật)

- **Trên Dashboard:** Test mode → **Mô phỏng giao dịch** → chọn tài khoản ngân hàng test, loại "Tiền vào", nhập `amount` (1.000–499.000.000đ) và nội dung chuyển khoản (chính là `orderCode`, vd `DHa1b2c3`) → hệ thống tạo giao dịch giả (`referenceCode` bắt đầu bằng `SB...`) và gửi webhook y hệt định dạng Live. Giới hạn **500 giao dịch mô phỏng/ngày** (reset 0h theo giờ VN).
- **Qua CLI** (nếu cài `sepay` CLI):
  ```bash
  sepay sandbox init --with-webhook-listen --yes
  sepay sandbox simulate payment_in --bank-account <bank-account-xid> --amount 100000 --code DHa1b2c3
  sepay webhook listen   # forward webhook về localhost
  ```
- Xem kết quả gửi (HTTP status + response body trả về từ server bạn) tại **Lịch sử gửi (Delivery history)** của webhook. Server phải trả **HTTP 200/201** kèm `{"success": true}` để SePay ghi nhận thành công; nếu không sẽ retry theo lịch Fibonacci (1,1,2,3,5,8,13 phút, tối đa 7 lần trong 5 giờ) — giống cơ chế Live.

### 6.3. API v2 Sandbox (nếu dùng API truy vấn giao dịch để dự phòng)

- Base URL riêng: `https://userapi-sandbox.sepay.vn/v2` (khác Production `userapi.sepay.vn/v2`).
- Tạo token sandbox tại Test mode → Company Settings → API Access → Create token (chỉ hiện đầy đủ 1 lần).
- Gọi: `Authorization: Bearer <SANDBOX_TOKEN>` — token sandbox **chỉ** xác thực được trên domain sandbox, không dùng lẫn với Production.

### 6.4. Test chuyển khoản thật (trước khi lên Production)

Khi đã pass hết test giả lập, nên test lại 1 lần bằng tài khoản ngân hàng thật đã liên kết (ở chế độ Live), chuyển khoản số tiền nhỏ (vd 1.000–2.000đ) đúng nội dung `orderCode`, để xác nhận toàn bộ pipeline thật (ngân hàng → SePay → webhook) hoạt động đúng trước khi release.

---

## 7. Các lỗi thường gặp

| Triệu chứng | Nguyên nhân phổ biến | Cách khắc phục |
| :--- | :--- | :--- |
| Không nhận được webhook | URL chưa cấu hình đúng trên dashboard, hoặc server local chưa expose qua ngrok/tunnel. | Kiểm tra lại Webhook URL, dùng tính năng "Test Webhook" để xác nhận kết nối. |
| `code` trong payload luôn `null` | Chưa cấu hình "Tiền tố nhận diện mã đơn hàng" trên dashboard, hoặc nội dung CK không đúng định dạng tiền tố. | Cấu hình tiền tố trong Webhook settings, hoặc fallback parse `content` bằng regex. |
| Webhook bị gọi lại nhiều lần cho cùng giao dịch | Server trả về lỗi `5xx`/timeout khiến SePay retry. | Xử lý nhanh, trả `200` ngay cả khi logic nghiệp vụ fail do không khớp đơn (không phải lỗi hệ thống); dùng `referenceCode` để chống xử lý trùng (idempotency). |
| Cập nhật sai đơn hàng / nhận tiền thiếu | Chỉ match theo nội dung mà không đối chiếu `transferAmount`. | Luôn so khớp cả `orderCode` **và** số tiền trước khi đánh dấu `PAID`. |
| Webhook giả mạo (không phải từ SePay) | Không kiểm tra header `Authorization`. | Luôn xác thực `Authorization: Apikey <key>` trước khi xử lý payload. |

---

## 8. So sánh nhanh với ZaloPay (đã có trong dự án)

| Tiêu chí | ZaloPay | SePay |
| :--- | :--- | :--- |
| Cách thanh toán | Ví điện tử / thẻ qua `order_url` | Chuyển khoản ngân hàng qua quét VietQR |
| Bước "tạo đơn" phía 3rd-party | Có (`POST /v2/create`) | Không — tự sinh QR, không gọi API tạo đơn |
| Xác thực callback | HMAC-SHA256 (`mac` + `key2`) | So khớp header `Authorization: Apikey ...` |
| Đối soát số tiền/đơn hàng | Qua `embed_data` (`courseId`) | Qua nội dung chuyển khoản (`code`/`content`) + `transferAmount` |
| Cơ chế dự phòng khi lỡ callback | API `/v2/query` | API liệt kê giao dịch `GET /userapi/transactions/list` (cần Access Token riêng, cấu hình trong **Công ty → API Tokens**) |
| Sandbox test | Tài khoản test công khai dùng chung (`0925226173`) | **Test mode** riêng của tài khoản bạn (cách ly Live) + giả lập giao dịch/webhook qua Dashboard hoặc CLI `sepay sandbox` |
