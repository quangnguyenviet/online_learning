# 🌐 Hướng Dẫn Deploy bằng Cloudflare Tunnel (máy tính cá nhân làm server)

Phương án thay thế cho [DEPLOYMENT_GUIDE.md](./DEPLOYMENT_GUIDE.md) khi dùng **1 máy tính cá nhân** (desktop/laptop ở nhà) làm server thay vì thuê VPS. Cloudflare Tunnel (`cloudflared`) tạo một kết nối outbound từ máy cá nhân ra Cloudflare, expose app ra domain public qua HTTPS mà **không cần mở port trên router/modem, không cần IP tĩnh**.

> Phù hợp demo/portfolio/dự án nhỏ. Nhược điểm so với VPS: máy phải bật 24/7, phụ thuộc đường truyền mạng nhà, tắt máy/mất điện/rớt mạng = downtime.

---

## 0. Yêu cầu

| Thành phần | Yêu cầu |
| :--- | :--- |
| Máy tính | Windows/macOS/Linux, chạy liên tục (không sleep), đủ RAM cho Kafka + Postgres + Redis + 2 app Java (khuyến nghị ≥ 8GB RAM) |
| Docker Desktop (Windows/macOS) hoặc Docker Engine (Linux) | Cài sẵn |
| Domain | 1 domain đã mua |
| Tài khoản Cloudflare | Free tier là đủ |
| Domain trỏ nameserver về Cloudflare | Bắt buộc — Cloudflare Tunnel chỉ hoạt động khi domain dùng Cloudflare làm DNS |

> Không cần mua thêm gì: không cần IP tĩnh, không cần port forwarding, không cần Certbot — Cloudflare tự cấp HTTPS ở biên (edge).

---

## 1. Thêm domain vào Cloudflare & đổi nameserver

1. Đăng nhập [dash.cloudflare.com](https://dash.cloudflare.com) → **Add a site** → nhập domain (ví dụ `quangnv.click`).
2. Chọn plan **Free**.
3. Cloudflare hiện 2 nameserver (ví dụ `xxx.ns.cloudflare.com`, `yyy.ns.cloudflare.com`) → vào trang quản lý domain (nơi mua domain) → đổi nameserver sang 2 giá trị này.
4. Đợi Cloudflare báo "Active" (thường vài phút đến vài giờ).

---

## 2. Cài `cloudflared` trên máy cá nhân

### Windows (PowerShell, chạy với quyền Admin)

```powershell
winget install --id Cloudflare.cloudflared
```

### macOS

```bash
brew install cloudflared
```

### Linux (Ubuntu/Debian)

```bash
curl -fsSL https://pkg.cloudflare.com/cloudflare-main.gpg | sudo gpg --dearmor -o /usr/share/keyrings/cloudflare-main.gpg
echo "deb [signed-by=/usr/share/keyrings/cloudflare-main.gpg] https://pkg.cloudflare.com/cloudflared $(lsb_release -cs) main" | sudo tee /etc/apt/sources.list.d/cloudflared.list
sudo apt update && sudo apt install cloudflared -y
```

---

## 3. Đăng nhập & tạo tunnel

```bash
cloudflared tunnel login
```

Lệnh này mở trình duyệt, chọn domain (`quangnv.click`) để cấp quyền — Cloudflare tạo file cert tại `~/.cloudflared/cert.pem` (Windows: `%USERPROFILE%\.cloudflared\cert.pem`).

Tạo tunnel (đặt tên tuỳ ý, ví dụ `online-learning`):

```bash
cloudflared tunnel create online-learning
```

Lệnh này tạo 1 file credentials JSON (ví dụ `~/.cloudflared/<TUNNEL_ID>.json`) — **giữ bí mật, không commit vào git**, và in ra `TUNNEL_ID`.

---

## 4. Tạo DNS record trỏ vào tunnel

```bash
cloudflared tunnel route dns online-learning api.quangnv.click
cloudflared tunnel route dns online-learning quangnv.click
```

Lệnh này tự tạo CNAME record trên Cloudflare, trỏ `api.quangnv.click` và `quangnv.click` vào tunnel — không cần vào dashboard tạo tay.

---

## 5. Cấu hình tunnel (`config.yml`)

Tạo file `~/.cloudflared/config.yml` (Windows: `%USERPROFILE%\.cloudflared\config.yml`):

```yaml
tunnel: online-learning
credentials-file: /home/<user>/.cloudflared/<TUNNEL_ID>.json

ingress:
  - hostname: api.quangnv.click
    service: http://localhost:8080
  - hostname: quangnv.click
    service: http://localhost:3000
  - service: http_status:404
```

> - `credentials-file`: đường dẫn tuyệt đối tới file JSON ở bước 3 (Windows dùng dạng `C:\Users\<user>\.cloudflared\<TUNNEL_ID>.json`).
> - Dòng `api.quangnv.click` trỏ vào backend (container `app`, port 8080 — xem [docker-compose.local.yaml](../docker-compose.local.yaml)).
> - Dòng `quangnv.click` trỏ vào frontend nếu serve local (ví dụ `npm run preview` hoặc Nginx container ở port 3000) — bỏ qua nếu deploy frontend trên Vercel/Netlify (xem bước 7).
> - Rule cuối `http_status:404` bắt buộc phải có, là fallback cho hostname không khớp.

---

## 6. Clone code, cấu hình secrets & chạy backend

Giống bước 2–3 của [DEPLOYMENT_GUIDE.md](./DEPLOYMENT_GUIDE.md):

```bash
git clone <repo-url> online_learning
cd online_learning
```

Điền giá trị thật vào `.env.production`:
- `source_code/servers/online_learning_core/.env.production`
- `source_code/servers/services/notification/.env.production`

Đổi `DB_PASSWORD`, `POSTGRES_PASSWORD` trong `docker-compose.local.yaml` sang giá trị thật.

Chạy stack:

```bash
ENV_FILE=.env.production docker compose -f docker-compose.local.yaml --profile infra up -d --build
```

Kiểm tra backend chạy ở `localhost:8080/online_learning` trước khi bật tunnel.

---

## 7. Chạy tunnel

Chạy thử (foreground, để xem log/lỗi):

```bash
cloudflared tunnel run online-learning
```

Nếu ổn, `https://api.quangnv.click/online_learning` phải hoạt động ngay (Cloudflare tự cấp HTTPS, không cần Certbot).

### Chạy tunnel như service (tự khởi động lại, chạy nền)

**Windows:**

```powershell
cloudflared service install
```

Cài `cloudflared` thành Windows Service, tự chạy khi khởi động máy, dùng `config.yml` ở bước 5.

**Linux:**

```bash
sudo cloudflared service install
sudo systemctl enable --now cloudflared
```

**macOS:**

```bash
sudo cloudflared service install
```

> Sau khi cài service, cập nhật lại `FRONTEND_URL` trong `.env` backend → domain frontend thật, và callback URL Zalopay → `https://api.quangnv.click/online_learning/...` (giống bước 4 của DEPLOYMENT_GUIDE.md).

---

## 8. Deploy frontend

### Cách A — Vercel/Netlify/Cloudflare Pages (khuyến nghị)

Giống hệt bước 5 Cách A của [DEPLOYMENT_GUIDE.md](./DEPLOYMENT_GUIDE.md): set `VITE_BASE_URL=https://api.quangnv.click/online_learning`, connect repo, trỏ domain `quangnv.click` theo hướng dẫn DNS của nhà cung cấp (không liên quan tunnel).

### Cách B — Serve ngay trên máy cá nhân qua tunnel

```bash
cd source_code/client
npm install && npm run build
npm install -g serve
serve -s dist -l 3000
```

> Frontend build bằng Vite, output nằm ở `dist` (không phải `build`) — `serve -s build` sẽ 404 vì thư mục đó không tồn tại.

Đảm bảo `config.yml` ở bước 5 có rule `quangnv.click → http://localhost:3000`. Muốn chạy nền lâu dài, dùng `pm2` hoặc chạy `serve` như Windows Service/systemd service riêng.

---

## 9. Tự khởi động lại khi máy reboot

Máy cá nhân dễ tắt/khởi động lại hơn VPS — cần đảm bảo cả Docker lẫn `cloudflared` tự chạy lại:

- **Docker Desktop (Windows/macOS):** bật "Start Docker Desktop when you log in" trong Settings.
- **Docker containers:** thêm `restart: unless-stopped` vào từng service trong `docker-compose.local.yaml`, hoặc chạy `docker compose ... up -d` trong 1 script khởi động (Task Scheduler/cron).
- **`cloudflared`:** nếu cài bằng `cloudflared service install` (bước 7) thì tự khởi động cùng hệ điều hành, không cần thêm gì.

---

## 10. Checklist trước khi go-live

- [ ] Domain đã Active trên Cloudflare (nameserver đã đổi)
- [ ] `.env.production` dùng password/secret thật
- [ ] Tunnel chạy dạng service (tự khởi động lại khi máy reboot), không chạy tay ở terminal
- [ ] Docker containers có `restart: unless-stopped` (tự chạy lại sau khi máy khởi động)
- [ ] `https://api.quangnv.click/online_learning` và `https://quangnv.click` hoạt động qua tunnel
- [ ] CORS (`FRONTEND_URL`) và callback URL Zalopay trỏ đúng domain production
- [ ] Backup Postgres định kỳ (`pg_dump` cron job hoặc volume snapshot)
- [ ] Không cần mở port nào trên router (tunnel là outbound-only) — kiểm tra router không có port-forward thừa từ lần thử trước
- [ ] Cân nhắc UPS/bộ lưu điện nếu khu vực hay mất điện, vì máy tắt = toàn bộ hệ thống down

---

## 11. So sánh nhanh với VPS

| Tiêu chí | VPS + Nginx + Certbot | Máy cá nhân + Cloudflare Tunnel |
| :--- | :--- | :--- |
| Chi phí | Thuê VPS hàng tháng | Miễn phí (chỉ tốn tiền điện) |
| Cần mở port / IP tĩnh | Có (80/443) | Không (tunnel outbound-only) |
| Uptime | Do nhà cung cấp VPS đảm bảo | Phụ thuộc máy + mạng nhà, dễ downtime hơn |
| HTTPS | Tự cấu hình Certbot | Cloudflare tự cấp, không cần làm gì |
| Phù hợp | Chạy ổn định dài hạn | Demo, test nhanh, không muốn tốn tiền VPS |
