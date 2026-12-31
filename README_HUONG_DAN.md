# Hướng Dẫn Đóng Gói APK "Lịch Âm Cát Tường" Cho Samsung Galaxy S25 Ultra

Thư mục này chứa trọn bộ mã nguồn **Android Native WebView Wrapper (Kotlin, API 35)** đóng gói ứng dụng **Lịch Âm Cát Tường** chạy **100% offline, toàn màn hình Edge-to-Edge** (tràn sát viền và quanh camera nốt ruồi) trên **Samsung Galaxy S25 Ultra**, hỗ trợ gốc bút **S Pen** (cảm ứng lực nhấn, chặn tì tay, tự chuyển Tẩy khi bấm nút sườn), lưu trữ **IndexedDB**, xuất/chia sẻ **PNG / ICS / JSON**, và gọi **Gemini AI** qua Kotlin bridge (không lỗi CORS).

---

## Cách 1: Tự động xuất file `.apk` bằng GitHub Actions (Nhanh nhất, không cần cài Android Studio)

1. Tạo repository mới trên GitHub (để **Private** cho cá nhân).
2. Giải nén file `.zip` và đưa **toàn bộ nội dung bên trong thư mục `LichAmCatTuong-Android-S25Ultra`** (bao gồm cả thư mục ẩn `.github/workflows/build-apk.yml`) lên repository đó.
   - *Mẹo:* Tải file qua trình duyệt web dễ sót thư mục ẩn `.github`, nên dùng **Git / GitHub Desktop**, hoặc tạo file `.github/workflows/build-apk.yml` trực tiếp trên GitHub rồi dán nội dung vào.
3. Vào tab **Actions** → chọn **Build Android APK (S25 Ultra)** → bấm **Run workflow**.
4. Chờ ~2–3 phút, tải artifact **`LichAmCatTuong-S25Ultra-APK`** về máy S25 Ultra, giải nén lấy `LichAmCatTuong-S25Ultra.apk` và bấm cài đặt (bật quyền *Cài đặt ứng dụng không xác định* khi One UI hỏi).

---

## Cách 2: Mở bằng Android Studio trên máy tính

1. Mở **Android Studio** → **Open** → chọn thư mục `LichAmCatTuong-Android-S25Ultra`.
2. Đợi Gradle sync (`compileSdk 35`, JDK 17).
3. Menu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
4. Lấy file `app/build/outputs/apk/debug/app-debug.apk` chép sang S25 Ultra cài đặt.

---

## Tối ưu toàn màn hình & S Pen trên Galaxy S25 Ultra

- **Tràn viền / Vùng cắt camera:** App mặc định bật *Immersive Full Screen* (ẩn thanh trạng thái & điều hướng; vuốt nhẹ cạnh trên/dưới để hiện tạm). Nếu One UI vẫn chừa dải đen cạnh camera nốt ruồi, vào **Cài đặt → Màn hình → Vùng cắt camera** (*Ứng dụng toàn màn hình*) và chọn **Hiện vùng cắt camera** cho **Lịch Âm Cát Tường**.
- **S Pen:** Tab **S Pen** mặc định bật **✋ Chỉ S Pen** để tì tay thoải mái không dính mực. Nhấn giữ **nút sườn S Pen** khi viết/chạm để tự động chuyển sang **Tẩy**.
- **Gemini AI:** Không nhập API Key vẫn chạy tốt **Offline Smart Engine**. Nhập **Gemini API Key** ở **Tiện ích → Cài đặt** để tư vấn sâu hơn (lưu cục bộ trên máy).
- **Dùng thử ngay:** Có sẵn file `lich-am-cat-tuong-standalone.html` trong thư mục gốc để mở trực tiếp trên trình duyệt trước khi đóng gói APK.
