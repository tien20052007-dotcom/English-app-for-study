# English-app-for-study
Ứng dụng tự phát triển để học tiếng Anh

## Cấu trúc
- `ClientApp` là ứng dụng JavaFX dùng FXML.
- `ServerMain` là server HTTP chạy trên mọi giao diện mạng (`0.0.0.0`).
- Client gửi chuỗi và audio WAV đến server để nhận phản hồi kiểm tra phát âm.

## Chạy server
1. Mở terminal tại thư mục dự án.
2. Chạy:
   - `mvn compile exec:java -Dexec.mainClass="com.study.english.server.ServerMain"`
3. Mặc định server lắng nghe `http://0.0.0.0:8080`.

## Chạy client
1. Mở terminal tại thư mục dự án.
2. Chạy:
   - `mvn javafx:run`
3. Lệnh này sẽ tự động khởi động server nội bộ và mở client.
4. Để chỉ định cổng server, tạo một cấu hình chạy trong IDE với tham số chương trình `9090`.
5. Trong giao diện client, nhập địa chỉ server và port nếu cần.

## Lưu ý
- Server chạy mạng (không chỉ local) nếu bạn cấu hình firewall và cho phép cổng.
- Tính năng kiểm tra phát âm hiện tại dùng cơ chế mô phỏng AI trong server.
- Nếu cần mở rộng, bạn có thể tích hợp OpenAI hoặc dịch vụ STT/TTS thực thụ vào `PronunciationService`.
