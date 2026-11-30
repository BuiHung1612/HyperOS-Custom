# HyperOS Custom

Bộ công cụ HyperOS do **HUNGBUI / Slowbuild** phát triển. Mã ứng dụng viết bằng **Kotlin**, giao diện **Jetpack Compose / Material 3**. Package: `com.slowbuild.hyperoscustom`; phiên bản: `1.0.0`.

<img src="docs/icon.png" width="128" alt="HyperOS Custom icon" />

Màn hình chính có trạng thái, ứng dụng theo dõi và nút **Enable protection / Check & repair**. Phần **Advanced options** chứa công tắc thủ công, lịch sử, whitelist, reconnect, quét ứng dụng, cấu hình key/package, giao diện và ngôn ngữ. Các quyền cần xác nhận vẫn mở trang hệ thống; app không giả vờ tự bật được Autostart.

## Bảo vệ thông báo

- Chọn Google Play services / microG dùng package `com.google.android.gms`, hoặc microG ReVanced `app.revanced.android.gms`. Theo dõi một provider tại một thời điểm; package tùy chỉnh nằm trong cấu hình nâng cao.
- Chỉ sửa danh sách **đọc được và không rỗng**: giữ package hiện có, thêm provider và chính HyperOS Custom trong một lần ghi, tránh thêm trùng. Không khôi phục bản lưu cũ, không tự thêm WeChat hay Play Store. Định dạng khác danh sách package phân cách bằng dấu phẩy sẽ được báo chưa tương thích và không ghi.
- Key không tồn tại, danh sách rỗng, định dạng không nhận diện, lỗi đọc và lỗi ghi được báo riêng. Key không tồn tại chưa đủ để kết luận ROM không hỗ trợ: cần kiểm tra tương thích trước khi thay đổi thủ công.
- Đọc lại sau ghi, chỉ xác nhận sửa thành công khi các package cần bảo vệ và package ban đầu vẫn còn.
- Phân biệt cấu hình, service đang chạy và Autostart của guard/provider. Lưu lần kiểm tra cuối, lần kiểm tra thành công, sửa thành công, lỗi gần nhất cùng thời điểm xảy ra; không xóa lịch sử lỗi khi lần sau phục hồi.
- “Monitoring verified” yêu cầu service đang chạy, quyền ghi, whitelist, kiểm tra thành công và Autostart của cả hai app đều đọc được là Enabled. Điều này **không chứng minh** nhận thông báo đầu cuối.
- Nút Autostart mở **App info của đúng package**. Trên K70 Pro / HyperOS 3, trang này có công tắc Autostart; trang Permissions không có công tắc đó.

## Tài nguyên và giới hạn

Service theo dõi **một key** bằng ContentObserver. Kiểm tra dự phòng mỗi 30 phút dùng coroutine delay, **không đánh thức máy**. Không có wake lock, alarm, truy cập mạng hay quét ứng dụng định kỳ. Thông báo chỉ cập nhật khi nội dung/trạng thái đổi. Quét app chỉ chạy khi người dùng yêu cầu.

UI cập nhật theo thay đổi preferences/lifecycle và trạng thái service; không có vòng polling mỗi vài giây. Khi UI ẩn, vòng thu thập UI dừng. Logo trong UI được giải mã thu nhỏ để tránh giữ bitmap gốc lớn. Bản release dùng R8 và thu gọn resources.

Thay đổi Autostart không có API theo dõi công khai: kiểm tra khi trở lại app, kiểm tra thủ công, sự kiện whitelist hoặc lịch dự phòng. Cảnh báo có thể trễ hơn 30 phút khi máy ngủ. Persistent notification hiển thị lỗi/cảnh báo service; background-only không có cảnh báo nền này và dễ bị ROM dừng hơn.

Chưa có Shizuku và không tự bật Autostart. Quyền Modify system settings không đủ để hứa sửa công tắc Autostart. HyperOS vẫn có thể dừng app hoặc tối ưu quyền tự khởi động. Reconnect bằng heartbeat chỉ gửi cho GMS/GSF khi chọn provider GMS; với ReVanced/package khác, app báo chưa kiểm chứng và không gửi tới Google thay thế.

App giữ `targetSdk 22` cho đường ghi private Settings.System của nền tảng gốc, `compileSdk 35`, `minSdk 21`. Compose/Activity được khóa vào dòng tương thích SDK 35. Android mới có thể chặn cài target cũ; khi cài bản thử bằng ADB trên Android 14+, cần `adb install --bypass-low-target-sdk-block ...`. Không phát hành qua Google Play.

## Build và test

Yêu cầu JDK 17, Android SDK platform 35. Đặt `ANDROID_HOME` hoặc `sdk.dir` trong `local.properties`. Gradle wrapper có sẵn.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:assembleRelease :app:lintDebug
```

Kiểm tra UI Compose trên **điện thoại thật đã kết nối**, không khởi động emulator:

```sh
ADB_COMMAND=/path/to/adb tools/test_device.sh '<device-serial>'
```

Không chạy cùng lúc với phiên đọc màn hình/instrumentation khác và không thao tác điện thoại khi test chạy. HyperOS có thể yêu cầu xác nhận mở Activity kiểm thử từ nền. UI tests dùng Activity riêng của bản debug và callback rỗng để không thay đổi cấu hình bảo vệ thật. Bộ test gồm logic whitelist/health và thao tác UI, bố cục 6 chiều rộng với cỡ chữ 130%. Build/test không thay thế kiểm tra push, ngủ sâu hoặc độ bền sau reboot trên máy thật.

APK debug: `app/build/outputs/apk/debug/app-debug.apk`. Release không có khóa ký là **unsigned**. CI chạy unit test, build, lint và upload APK/report; không tự boot emulator hay phát hành Releases. UI tests cần chạy trên thiết bị kết nối.

Để ký bản phát hành riêng, tạo và giữ cố định khóa mới. Biến môi trường: `HYPEROS_CUSTOM_KEYSTORE_FILE`, `HYPEROS_CUSTOM_KEYSTORE_PASSWORD`, `HYPEROS_CUSTOM_KEY_ALIAS`, `HYPEROS_CUSTOM_KEY_PASSWORD` (mặc định bằng store password). CI dùng secrets `SIGNING_KEYSTORE_BASE64`, `SIGNING_KEYSTORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. Không dùng khóa/cache tác giả gốc.

Application ID mới không tự nhập cấu hình bản gốc. Nếu cài song song, tắt service bản gốc để tránh hai app cùng ghi whitelist. Repo từ xa và bản phát hành chính thức chưa được tạo.

## Nguồn gốc và giấy phép

Fork từ FCMGuard-HyperOS, tác giả gốc Yijie Gao (ReedGAOOO), nền tảng commit `399af21`. Các thay đổi và định hướng HyperOS Custom thuộc HUNGBUI / Slowbuild. Giữ thông báo bản quyền gốc cùng giấy phép MIT trong [LICENSE](LICENSE).

Tài liệu điều tra nền tảng: https://github.com/dingwen07/hyperos-fcm-fix
