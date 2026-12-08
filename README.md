# SmartAlarm

Ứng dụng báo thức cá nhân trên Android (Kotlin + Jetpack Compose) giúp chống ngủ quên bằng cách bắt buộc người dùng di chuyển đến một vị trí cố định và quét đúng mã QR/Barcode đã đăng ký trước để tắt chuông.

## Tính năng chính
* **Tắt báo thức bằng mã QR/Barcode:** Đăng ký bất kỳ mã vạch hoặc mã QR nào (trên bình nước, đồ dùng trong nhà tắm, bàn làm việc...) làm chìa khóa tắt chuông.
* **Hỗ trợ quét trong bóng tối:** Tự động bật đèn flash khi mở camera quét mã và tắt ngay khi hoàn tất.
* **Chống gian lận (Anti-Cheat):** Chặn nút Back hệ thống, ẩn nút tắt/hoãn (Snooze), ép âm lượng báo thức tối đa và hiển thị đè lên màn hình khóa (`FullScreenIntent`).
* **Đánh thức chính xác:** Sử dụng `AlarmManager.setAlarmClock()` kết hợp `ForegroundService` để đảm bảo chuông kêu đúng giờ ngay cả khi máy ở chế độ tiết kiệm pin (Doze mode).

## Tech Stack
* **Ngôn ngữ & UI:** Kotlin, Jetpack Compose (Material 3)
* **Lưu trữ:** Jetpack DataStore Preferences
* **Camera & Nhận diện:** CameraX, Google ML Kit Barcode Scanning
* **Kiến trúc:** Single-Activity MVVM (`Min SDK 26`)

## Cài đặt & Sử dụng
1. Clone repository và mở bằng **Android Studio**:
   ```bash
   git clone https://github.com/quanpt090706/SmartAlarm```
2. Bật USB Debugging trên điện thoại Android, cắm cáp vào máy tính và bấm Run (Shift + F10)

3. Sau khi cài đặt, vào Cài đặt > Ứng dụng > SmartAlarm trên điện thoại để cấp đủ quyền:

- Báo thức & lời nhắc: Cho phép.

- Thông báo toàn màn hình: Bật.

- Pin: Chọn Không hạn chế (Unrestricted).
