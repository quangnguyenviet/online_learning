# [SePay] Webhook không gọi dù tiền đã vào tài khoản

Chuyển khoản thật tiền vào rồi, giao dịch hiện trên dashboard SePay nhưng cột `code` (mã thanh toán) bị rỗng, nên webhook lọc theo tiền tố `DH` không bao giờ khớp và không được gọi.

Nguyên nhân: `orderCode` sinh ra có cả chữ thường (vd `DHd50045ff`), trong khi **Cấu hình chung → Cấu trúc mã thanh toán** trên SePay mặc định chỉ nhận số, nên không tách được `code`.

Cách sửa: vào SePay → Cấu hình chung → Cấu trúc mã thanh toán → đổi sang cho phép cả chữ và số.

Lưu ý: nút "Test Webhook" không đi qua bước tách `code`/lọc tiền tố nên test pass không đảm bảo giao dịch thật sẽ gọi được webhook — khi debug phải kiểm tra cột `code` của giao dịch thật trước.
