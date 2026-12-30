# 🚀 Hướng Dẫn Deploy Production

Quy trình triển khai dự án lên môi trường production bằng 1 VPS + Docker Compose + reverse proxy HTTPS. Phù hợp quy mô demo/portfolio/dự án nhỏ, chi phí thấp, dễ vận hành.

---

## 0. Yêu cầu hạ tầng

| Thành phần | Yêu cầu tối thiểu |
| :--- | :--- |
| VPS | 2 vCPU / 4GB RAM trở lên (Kafka + Postgres + Redis + 2 app Java khá tốn RAM) |
| OS | Ubuntu 22.04 LTS |
| Domain | 1 domain đã mua, trỏ được DNS A record |
| Docker & Docker Compose | cài sẵn trên VPS |

> Lý do bắt buộc có domain + HTTPS: ZaloPay yêu cầu callback URL (`callback_url`) phải là HTTPS public để gửi kết quả thanh toán về server.

---

## 1. Chuẩn bị VPS

```bash
# SSH vào VPS, cài Docker
curl -fsSL https://get.docker.com | sh
sudo usermod -aG docker $USER

# Cài Docker Compose plugin (thường đã kèm theo Docker mới)
docker compose version
```

Trỏ DNS domain về IP VPS:

| Record | Host | Value |
| :--- | :--- | :--- |
| A | `api.yourdomain.com` | IP VPS (backend) |
| A | `yourdomain.com` / `www` | IP VPS hoặc IP Vercel (frontend, nếu serve riêng) |

---

## 2. Clone code & cấu hình secrets trên VPS

```bash
git clone <repo-url> online_learning
cd online_learning
```

Điền giá trị thật vào các file `.env.production` (đã có sẵn placeholder, gitignore, không commit):

- `source_code/servers/online_learning_core/.env.production`: `JWT_SIGNER_KEY`, `DB_*`, `REDIS_*`, Zalopay key/secret, S3/R2 key...
- `source_code/servers/services/notification/.env.production`: `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` (app password Gmail hoặc SMTP khác)

> Đổi `DB_PASSWORD`, `POSTGRES_PASSWORD` trong `docker-compose.local.yaml` sang giá trị thật, không dùng `12345` như local dev.

---

## 3. Build & chạy backend bằng Docker Compose

```bash
ENV_FILE=.env.production docker compose -f docker-compose.local.yaml --profile infra up -d --build
```

> `ENV_FILE` quyết định file nào được mount vào container làm `.env` của app (mặc định `.env.development` nếu không set) — xem comment đầu `docker-compose.local.yaml`.

Lệnh này build và chạy toàn bộ: Postgres, Redis, Kafka (+ Zookeeper), Kafka UI, `eureka-server`, `app` (core API), `notification-service`.

Kiểm tra:

```bash
docker compose -f docker-compose.local.yaml ps
docker compose -f docker-compose.local.yaml logs -f app
```

Backend chạy ở `localhost:8080/online_learning` trên VPS — bước tiếp theo là expose ra ngoài qua domain + HTTPS.

---

## 4. Reverse proxy + HTTPS (Nginx + Certbot)

Cài Nginx trên VPS (ngoài container, hoặc thêm container Nginx riêng):

```bash
sudo apt install nginx certbot python3-certbot-nginx -y
```

Tạo config `/etc/nginx/sites-available/api.yourdomain.com`:

```nginx
server {
    listen 80;
    server_name api.yourdomain.com;

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

```bash
sudo ln -s /etc/nginx/sites-available/api.yourdomain.com /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
sudo certbot --nginx -d api.yourdomain.com
```

Certbot tự cấu hình HTTPS và tự gia hạn cert. Sau bước này: `https://api.yourdomain.com/online_learning` phải hoạt động.

Cập nhật lại:
- `FRONTEND_URL` trong `.env` backend → domain frontend thật (dùng cho CORS, email link...).
- Callback URL Zalopay trong cấu hình backend → `https://api.yourdomain.com/online_learning/...`.

---

## 5. Deploy frontend

### Cách A — Vercel/Netlify/Cloudflare Pages (khuyến nghị)

```bash
cd source_code/client
```

- Điền `.env.production` (đã có sẵn placeholder): `VITE_BASE_URL=https://api.yourdomain.com/online_learning`
- Connect repo với Vercel/Netlify, set build command `npm run build`, output `build/`.
- Set domain `yourdomain.com` trỏ vào Vercel/Netlify theo hướng dẫn DNS của họ.

### Cách B — Serve static ngay trên VPS bằng Nginx

```bash
npm install && npm run build
sudo cp -r build/* /var/www/yourdomain.com/
```

Thêm 1 server block Nginx khác trỏ `root /var/www/yourdomain.com;` cho domain gốc, rồi `certbot --nginx -d yourdomain.com`.

---

## 6. CI/CD cơ bản (tuỳ chọn, khuyến nghị)

GitHub Actions: khi push vào `main` → SSH vào VPS → `git pull && docker compose -f docker-compose.local.yaml --profile infra up -d --build`.

Secrets cần set trong GitHub repo: `VPS_HOST`, `VPS_USER`, `VPS_SSH_KEY`. Không đưa secrets `.env` backend vào git — giữ trực tiếp trên VPS.

---

## 7. Checklist trước khi go-live

- [ ] `.env.production` dùng password/secret thật, không copy từ `.env.development`
- [ ] HTTPS hoạt động cho cả domain frontend và backend
- [ ] CORS (`FRONTEND_URL`) trỏ đúng domain frontend production
- [ ] Callback URL Zalopay cập nhật sang domain production, test 1 giao dịch thật trên sandbox
- [ ] Backup Postgres định kỳ (`pg_dump` cron job hoặc volume snapshot)
- [ ] Giới hạn port mở trên VPS (chỉ mở 80/443/22, đóng 5432/6379/9092 ra ngoài — chỉ bind `127.0.0.1` hoặc dùng firewall `ufw`)
- [ ] Theo dõi log/alert cơ bản (`docker compose logs`, hoặc tích hợp Sentry/Grafana nếu cần)

---

## 8. Mở rộng khi lên quy mô lớn hơn

Khi traffic/user tăng, cân nhắc tách dần:

- DB → managed Postgres (RDS, Neon, Supabase...)
- Redis → managed Redis (Upstash, ElastiCache...)
- Kafka → managed (Confluent Cloud, Upstash Kafka) để giảm RAM cho VPS
- Nhiều instance `app` phía sau load balancer nếu cần scale ngang

Việc này không bắt buộc ngay từ đầu — bắt đầu với 1 VPS + Docker Compose là đủ và đúng chuẩn cho giai đoạn demo/sản phẩm nhỏ.
