# English-app-for-study
Ứng dụng tự phát triển để học tiếng Anh

## Tính năng
- **Từ vựng theo chủ đề** — 10 chủ đề (chào hỏi, gia đình, ăn uống, mua sắm, du lịch, công việc, sức khỏe, thời tiết, sở thích, giao thông), mỗi chủ đề 15 từ có phiên âm, nghĩa, câu ví dụ.
  - *Thẻ từ*: nghe (thường/chậm), che nghĩa để tự kiểm tra, ghi âm và chấm điểm từ hoặc câu ví dụ, đánh dấu đã thuộc.
  - *Trắc nghiệm*: 10 câu mỗi lượt (Anh → Việt, Việt → Anh, nghe → chọn từ).
  - *Danh sách*: bảng toàn bộ từ của chủ đề.
- **Hội thoại giao tiếp** — 10 tình huống (làm quen, nhà hàng, hỏi đường, mua sắm, khách sạn, khám bệnh, phỏng vấn, gọi điện, sân bay, hẹn cuối tuần). Chọn vai, app đọc lời của vai kia, bạn nói lời của mình và được chấm từng câu.
- **Trò chuyện với AI** — luyện viết/nói tự do với Lily (cần Claude API key); nút "Nói" chuyển giọng nói thành chữ.
- **Tra cứu** — phiên âm, nghĩa (bộ từ vựng của app, sau đó từ điển trực tuyến dictionaryapi.dev), luyện đọc câu bất kỳ.
- Tiến độ học lưu ở `~/.english-study/progress.properties`.

## Giọng nói và chấm phát âm
- Đọc mẫu và chấm phát âm dùng bộ giọng nói có sẵn của Windows (System.Speech, en-US) qua PowerShell — không cần cài thêm gì.
- Chấm điểm: câu bạn đọc được so khớp với câu mẫu bằng bộ nhận dạng giọng nói; mỗi từ được tô màu xanh/cam/đỏ theo độ rõ.
- Ghi âm tự dừng khi bạn ngừng nói ~1,3 giây; âm thanh được cắt khoảng lặng và tăng âm lượng trước khi chấm.
- Nếu không nghe thấy giọng: kiểm tra Windows *Cài đặt > Quyền riêng tư > Micro* (cho phép ứng dụng máy tính dùng micro).

## Thêm nội dung học
Sửa các file văn bản trong `src/main/resources/com/study/english/data/`:
- `topics.txt` — `@topic|id|Tên tiếng Việt|English name`, rồi mỗi dòng `từ|phiên âm|loại từ|nghĩa|câu ví dụ|dịch câu ví dụ`.
- `dialogues.txt` — `@dialogue|id|Tên tiếng Việt|English title|Vai A|Vai B`, rồi mỗi dòng `A|câu tiếng Anh|bản dịch` hoặc `B|...`.

## Cấu trúc
- `ClientApp` là ứng dụng JavaFX dùng FXML; các màn hình học nằm trong gói `ui`.
- `ServerMain` là server HTTP nội bộ (`127.0.0.1`) cung cấp tra cứu, chấm phát âm, nhận dạng giọng nói.

## Chạy
1. Mở terminal tại thư mục dự án.
2. Chạy `mvn javafx:run` (tự khởi động server nội bộ và mở client), hoặc chạy `AppLauncher` trong IntelliJ.
3. Chỉ chạy server: `mvn compile exec:java -Dexec.mainClass="com.study.english.server.ServerMain"`.
