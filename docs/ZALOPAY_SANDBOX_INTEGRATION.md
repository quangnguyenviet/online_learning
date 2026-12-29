# Hướng dẫn tích hợp ZaloPay Sandbox (API v2) với tài khoản Test công khai

Tài liệu này hướng dẫn chi tiết cách thiết lập, tích hợp và kiểm thử cổng thanh toán **ZaloPay Sandbox (API v2)** sử dụng tài khoản developer test công khai tại `sbmc.zalopay.vn`.

> [!WARNING]
> Tài khoản `0925226173` là tài khoản Sandbox công khai do ZaloPay cung cấp cho mục đích phát triển và kiểm thử. **Không** sử dụng thông tin kết nối Sandbox này cho môi trường Production, và **không** dùng dữ liệu thật/nhạy cảm khi test trên tài khoản dùng chung.

> **Tài liệu chính thức:** [ZaloPay Developers - Bắt đầu tích hợp](https://developers.zalopay.vn/v1/start/)

---

## 1. Lấy thông tin kết nối từ ZaloPay Sandbox Portal

1. Truy cập cổng quản lý Merchant Sandbox: **[https://sbmc.zalopay.vn](https://sbmc.zalopay.vn)**
2. Đăng nhập bằng tài khoản test công khai:
   - **Số điện thoại / Tài khoản:** `0925226173`
   - **Mật khẩu:** `Z@lopay123`
3. Sau khi đăng nhập, vào mục quản lý ứng dụng / tích hợp (**App Info** / **Thông tin kết nối**) để lấy 3 thông số quan trọng:
   - **`app_id`**: Mã định danh ứng dụng Merchant (kiểu số nguyên, ví dụ `2553`).
   - **`key1`**: Khóa bí mật dùng để tạo chữ ký `mac` khi gửi request sang ZaloPay (`/v2/create`, `/v2/query`).
   - **`key2`**: Khóa bí mật dùng để xác thực chữ ký `mac` khi ZaloPay gọi **Callback (Webhook)** về server của bạn.
4. **(Khuyến nghị)** Cấu hình **Callback URL** mặc định trên portal `sbmc.zalopay.vn` hoặc truyền trực tiếp qua trường `callback_url` khi gọi API tạo đơn.

---

## 2. Luồng thanh toán tổng quan (Payment Flow)

```mermaid
sequenceDiagram
    actor User as Người dùng (Client)
    participant FE as Frontend (React)
    participant BE as Backend (Spring Boot)
    participant ZP as ZaloPay Sandbox

    User->>FE: Chọn khóa học & bấm Thanh toán ZaloPay
    FE->>BE: POST /api/payments/zalopay/create
    BE->>BE: Tạo app_trans_id (yyMMdd_xxx) & ký MAC (key1)
    BE->>ZP: POST https://sb-openapi.zalopay.vn/v2/create
    ZP-->>BE: Trả về order_url, zp_trans_token
    BE-->>FE: Trả về order_url
    FE->>User: Chuyển hướng sang order_url (hoặc hiển thị QR)
    User->>ZP: Xác nhận thanh toán (Thẻ test / ZaloPay Sandbox App)
    ZP->>BE: POST callback_url (kèm data & mac)
    BE->>BE: Xác thực mac bằng key2 & cập nhật trạng thái đơn hàng
    BE-->>ZP: { "return_code": 1, "return_message": "success" }
    ZP-->>FE: Redirect về redirecturl (trong embed_data)
```

---

## 3. Chi tiết các API ZaloPay Sandbox v2

### 3.1. API Tạo đơn hàng (`POST /v2/create`)

- **Endpoint Sandbox:** `https://sb-openapi.zalopay.vn/v2/create`
- **Method:** `POST`
- **Content-Type:** `application/json` (hoặc `application/x-www-form-urlencoded`)

#### Tham số Request chính

| Trường | Kiểu | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `app_id` | Integer | Có | `app_id` lấy từ `sbmc.zalopay.vn`. |
| `app_user` | String | Có | ID hoặc username người dùng trên hệ thống của bạn. |
| `app_trans_id` | String | Có | Mã giao dịch duy nhất theo định dạng **`yyMMdd_xxxx`** (theo giờ VN `GMT+7`, tối đa 40 ký tự). Ví dụ: `261218_100001`. |
| `app_time` | Long | Có | Thời gian tạo đơn (Unix timestamp tính bằng **milliseconds**). |
| `amount` | Long | Có | Số tiền thanh toán (VND). |
| `item` | String (JSON) | Có | Chuỗi JSON mảng sản phẩm, ví dụ: `"[]"`. |
| `embed_data` | String (JSON) | Có | Chuỗi JSON dữ liệu mở rộng. Có thể truyền `redirecturl` tại đây để ZaloPay điều hướng user về Frontend sau khi thanh toán: `"{\"redirecturl\":\"http://localhost:5173/payment/result\"}"`. |
| `description` | String | Có | Mô tả đơn hàng hiển thị cho người dùng. |
| `bank_code` | String | Không | Để trống `""` để mở cổng chọn nhiều phương thức (Ví ZaloPay, ATM, Visa/Master), hoặc `"zalopayapp"` để mở trực tiếp ví/QR ZaloPay. |
| `callback_url` | String | Khuyến nghị | URL public để ZaloPay gọi webhook khi thanh toán thành công. |
| `mac` | String | Có | Chữ ký bảo mật HMAC-SHA256 dùng **`key1`**. |

#### Công thức tạo `mac` cho `/v2/create`

```text
hmac_input = app_id + "|" + app_trans_id + "|" + app_user + "|" + amount + "|" + app_time + "|" + embed_data + "|" + item
mac = HMAC_SHA256(key1, hmac_input) // xuất ra chuỗi hex chữ thường
```

#### Response mẫu từ ZaloPay

```json
{
  "return_code": 1,
  "return_message": "Giao dịch thành công",
  "sub_return_code": 1,
  "sub_return_message": "",
  "zp_trans_token": "ACq1...",
  "order_url": "https://sbgateway.zalopay.vn/openinapp?order=...",
  "order_token": "..."
}
```

- Khi `return_code == 1`, Backend trả `order_url` về cho Frontend để chuyển hướng người dùng (`window.location.href = order_url`).

---

### 3.2. Xử lý Callback / Webhook từ ZaloPay

Khi người dùng thanh toán thành công, ZaloPay Server sẽ gửi HTTP `POST` (JSON) tới `callback_url`.

#### Payload ZaloPay gửi về

```json
{
  "data": "{\"app_id\":2553,\"app_trans_id\":\"261218_100001\",\"app_time\":1797600000000,\"app_user\":\"user123\",\"amount\":199000,\"embed_data\":\"{}\",\"item\":\"[]\",\"zp_trans_id\":261218000000001,\"server_time\":1797600010000,\"channel\":38,\"merchant_user_id\":\"...\",\"user_fee_amount\":0,\"discount_amount\":0}",
  "mac": "d8d33baf449b31d7f9b94fa50d7c942c08cd4d83f28fa185557da21acb104f67",
  "type": 1
}
```

#### Xác thực chữ ký `mac` bằng **`key2`**

```text
computed_mac = HMAC_SHA256(key2, request.data)
if (computed_mac.equalsIgnoreCase(request.mac)) {
    // Hợp lệ -> Parse JSON từ request.data, đối chiếu số tiền & cập nhật đơn hàng
} else {
    // Chữ ký không hợp lệ -> Từ chối xử lý
}
```

#### Response bắt buộc trả về cho ZaloPay (HTTP `200 OK`)

- **Thành công:**
  ```json
  {
    "return_code": 1,
    "return_message": "success"
  }
  ```
- **Thất bại / Sai chữ ký / Lỗi hệ thống** (ZaloPay sẽ retry callback theo chu kỳ nếu nhận `return_code != 1`):
  ```json
  {
    "return_code": 2,
    "return_message": "fail"
  }
  ```

---

### 3.3. API Truy vấn trạng thái đơn hàng (`POST /v2/query`)

Dùng làm cơ chế dự phòng (fallback) nếu server bị gián đoạn không nhận được Callback, hoặc khi Frontend quay lại trang kết quả và cần kiểm tra chắc chắn trạng thái giao dịch.

- **Endpoint Sandbox:** `https://sb-openapi.zalopay.vn/v2/query`
- **Method:** `POST`

#### Tham số Request

| Trường | Kiểu | Bắt buộc | Mô tả |
| :--- | :--- | :---: | :--- |
| `app_id` | Integer | Có | `app_id` của bạn. |
| `app_trans_id` | String | Có | Mã giao dịch đã gửi lúc tạo đơn (`yyMMdd_xxxx`). |
| `mac` | String | Có | Chữ ký HMAC-SHA256 dùng **`key1`**. |

#### Công thức tạo `mac` cho `/v2/query`

```text
hmac_input = app_id + "|" + app_trans_id + "|" + key1
mac = HMAC_SHA256(key1, hmac_input)
```

#### Ý nghĩa `return_code` trả về

- `1`: **Thành công** (Đã thanh toán).
- `2`: **Thất bại** (Kiểm tra thêm `sub_return_code`).
- `3`: **Đang xử lý / Chưa thanh toán** (Tiếp tục chờ callback hoặc query lại sau).

---

## 4. Mẫu cấu hình & Code minh họa (Java Spring Boot)

### 4.1. Cấu hình biến môi trường (`.env` / `application.yaml`)

```yaml
zalopay:
  app-id: ${ZALOPAY_APP_ID} # Lấy từ sbmc.zalopay.vn
  key1: ${ZALOPAY_KEY1}     # Lấy từ sbmc.zalopay.vn
  key2: ${ZALOPAY_KEY2}     # Lấy từ sbmc.zalopay.vn
  create-url: https://sb-openapi.zalopay.vn/v2/create
  query-url: https://sb-openapi.zalopay.vn/v2/query
  callback-url: https://<your-ngrok-or-domain>/api/payments/zalopay/callback
  redirect-url: http://localhost:5173/payment/result
```

### 4.2. Hàm tiện ích tính HMAC-SHA256

```java
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

public final class ZaloPayHmacUtil {
    private ZaloPayHmacUtil() {}

    public static String hmacSha256(String key, String data) {
        try {
            Mac hmac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKey = new SecretKeySpec(
                    key.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
            hmac.init(secretKey);
            byte[] hash = hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                String h = Integer.toHexString(0xff & b);
                if (h.length() == 1) hex.append('0');
                hex.append(h);
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256", e);
        }
    }
}
```

### 4.3. Tạo `app_trans_id` đúng chuẩn `yyMMdd_xxxx`

```java
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ThreadLocalRandom;

public static String generateAppTransId() {
    String datePrefix = ZonedDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))
            .format(DateTimeFormatter.ofPattern("yyMMdd"));
    int randomSuffix = ThreadLocalRandom.current().nextInt(100000, 999999);
    return datePrefix + "_" + randomSuffix;
}
```

---

## 5. Hướng dẫn kiểm thử (Testing) trên Localhost

### 5.1. Expose Localhost để nhận Callback
ZaloPay Server không thể gọi trực tiếp vào `http://localhost:8080`. Khi dev ở máy cá nhân, bạn cần tạo URL công khai bằng **Ngrok** hoặc **Cloudflare Tunnel**:

```powershell
# Ví dụ dùng ngrok trỏ vào cổng backend (ví dụ 8080)
ngrok http 8080
```

Sau đó lấy URL HTTPS (ví dụ `https://abc123.ngrok-free.app`) để cấu hình:
`callback_url = https://abc123.ngrok-free.app/api/payments/zalopay/callback`

### 5.2. Dữ liệu thẻ test Sandbox
Khi mở `order_url` (nếu để `bank_code: ""` để hiện cổng thanh toán web), bạn có thể dùng thông tin thẻ test của ZaloPay Sandbox:

- **Thẻ quốc tế (Credit/Debit - Visa):**
  - Số thẻ: `4111111111111111`
  - Tên chủ thẻ: `NGUYEN VAN A`
  - Ngày hết hạn (`MM/YY`): `01/25` (hoặc ngày hợp lệ theo form sandbox)
  - CVV: `123`
- **Thẻ ATM nội địa:**
  - Số thẻ: `9704540000000062` hoặc `9704540000000070`
  - Tên chủ thẻ: `NGUYEN VAN A`
  - Ngày phát hành: `10/18`

---

## 6. Các lỗi thường gặp khi tích hợp Sandbox

| Triệu chứng / Mã lỗi | Nguyên nhân phổ biến | Cách khắc phục |
| :--- | :--- | :--- |
| Lỗi `mac` không hợp lệ (`return_code: -401` / invalid mac) | Sai thứ tự trường nối chuỗi `hmac_input`, dùng nhầm `key2` cho `/v2/create`, hoặc chuỗi `item` / `embed_data` khác giữa payload gửi đi và chuỗi ký. | Kiểm tra đúng thứ tự `app_id\|app_trans_id\|app_user\|amount\|app_time\|embed_data\|item` và dùng `key1`. |
| Lỗi `app_trans_id` không hợp lệ hoặc trùng | Không bắt đầu bằng ngày hiện tại `yyMMdd_` theo múi giờ `Asia/Ho_Chi_Minh`, hoặc bị trùng với giao dịch cũ trên cùng tài khoản test công khai. | Sinh hậu tố ngẫu nhiên/duy nhất (ví dụ kết hợp timestamp + random hoặc order ID) vì tài khoản test `0925226173` có nhiều người dùng chung. |
| Thanh toán xong nhưng DB không cập nhật | `callback_url` là `localhost` hoặc chưa mở firewall; hoặc server trả về HTTP khác `200`. | Dùng `ngrok` / `cloudflared` cho local và gọi thêm `/v2/query` để đồng bộ trạng thái đơn hàng. |
| Xác thực Callback thất bại | Dùng `key1` thay vì `key2`, hoặc tự serialize lại object `data` thay vì dùng nguyên chuỗi `data` thô từ ZaloPay. | Luôn tính `HMAC_SHA256(key2, rawDataString)` trực tiếp trên trường `data` nhận được. |
