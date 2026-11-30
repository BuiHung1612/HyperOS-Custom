# HyperOS Custom

Bộ công cụ HyperOS do **HUNGBUI / Slowbuild** phát triển. Mã ứng dụng viết bằng **Kotlin**, giao diện **Jetpack Compose / Material 3**. Package: `com.slowbuild.hyperoscustom`; phiên bản: `1.0.0`.

<img src="docs/icon.png" width="128" alt="HyperOS Custom icon" />

Màn hình chính có thẻ trạng thái với nút **Enable protection / Check & repair**, dòng **Next** (bấm được, đưa thẳng tới bước cần làm) và lưới 2×2 bốn thẻ: **Push service**, **Protected apps**, **Autostart automation** (Shizuku) và **Advanced options**. Bấm thẻ nào thì mở màn tương ứng. Giao diện chỉ có hai kiểu đen thuần / trắng (hoặc theo hệ thống); nút ở góc trên phải đổi nhanh. Phần **Advanced options** chứa công tắc thủ công, lịch sử, whitelist, reconnect, quét ứng dụng, cấu hình key/package, ngôn ngữ và **Check for updates**. Các quyền cần xác nhận vẫn mở trang hệ thống; nếu không dùng Shizuku thì app không tự bật được Autostart.

## Bảo vệ thông báo

- **Push service**: chọn một hay nhiều dịch vụ push, gồm Google Play services (`com.google.android.gms`) và microG ReVanced (`app.revanced.android.gms`); package tùy chỉnh nằm trong cấu hình nâng cao.
- **Protected apps**: thêm các app khác cần giữ khỏi bị hạn chế nền (ví dụ app nhắn tin, Shizuku, CarWith). Hộp thoại có ô tìm kiếm; mặc định chỉ liệt kê app có nhận push FCM, bật **Show all apps** để thấy mọi app có icon khởi chạy. Cấu hình lưu thành danh sách package phân cách bằng dấu phẩy.
- Chỉ sửa danh sách **đọc được và không rỗng**: giữ package hiện có, thêm provider và chính HyperOS Custom trong một lần ghi, tránh thêm trùng. Không khôi phục bản lưu cũ, không tự thêm WeChat hay Play Store. Định dạng khác danh sách package phân cách bằng dấu phẩy sẽ được báo chưa tương thích và không ghi.
- Key không tồn tại, danh sách rỗng, định dạng không nhận diện, lỗi đọc và lỗi ghi được báo riêng. Key không tồn tại chưa đủ để kết luận ROM không hỗ trợ: cần kiểm tra tương thích trước khi thay đổi thủ công.
- Đọc lại sau ghi, chỉ xác nhận sửa thành công khi các package cần bảo vệ và package ban đầu vẫn còn.
- Phân biệt cấu hình, service đang chạy và Autostart của guard/provider. Lưu lần kiểm tra cuối, lần kiểm tra thành công, sửa thành công, lỗi gần nhất cùng thời điểm xảy ra; không xóa lịch sử lỗi khi lần sau phục hồi.
- “Monitoring verified” yêu cầu service đang chạy, quyền ghi, whitelist, kiểm tra thành công và Autostart của cả hai app đều đọc được là Enabled. Điều này **không chứng minh** nhận thông báo đầu cuối.
- Nút Autostart mở **App info của đúng package**. Trên K70 Pro / HyperOS 3, trang này có công tắc Autostart; trang Permissions không có công tắc đó.

## Tài nguyên và giới hạn

Service theo dõi **một key** bằng ContentObserver. Kiểm tra dự phòng mỗi 30 phút dùng coroutine delay, **không đánh thức máy**. Không có wake lock hay quét ứng dụng định kỳ. Truy cập mạng chỉ dùng để kiểm tra bản cập nhật (xem bên dưới), tối đa một lần mỗi 24 giờ khi mở app và khi bạn bấm kiểm tra. Thông báo chỉ cập nhật khi nội dung/trạng thái đổi. Quét app chỉ chạy khi người dùng yêu cầu.

UI cập nhật theo thay đổi preferences/lifecycle và trạng thái service; không có vòng polling mỗi vài giây. Khi UI ẩn, vòng thu thập UI dừng. Bản release dùng R8 và thu gọn resources.

Thay đổi Autostart không có API theo dõi công khai: kiểm tra khi trở lại app, kiểm tra thủ công, sự kiện whitelist hoặc lịch dự phòng. Cảnh báo có thể trễ hơn 30 phút khi máy ngủ. Persistent notification hiển thị lỗi/cảnh báo service; background-only không có cảnh báo nền này và dễ bị ROM dừng hơn.

Không có Shizuku thì app không tự bật Autostart: quyền Modify system settings không đủ để sửa công tắc này (xem mục Shizuku bên dưới). HyperOS vẫn có thể dừng app hoặc tối ưu quyền tự khởi động. Reconnect bằng heartbeat chỉ gửi cho GMS/GSF khi chọn provider GMS; với ReVanced/package khác, app báo chưa kiểm chứng và không gửi tới Google thay thế.

App giữ `targetSdk 22` cho đường ghi private Settings.System của nền tảng gốc, `compileSdk 35`, `minSdk 24` (thư viện Shizuku API yêu cầu). Compose/Activity được khóa vào dòng tương thích SDK 35. Android mới có thể chặn cài target cũ; khi cài bản thử bằng ADB trên Android 14+, cần `adb install --bypass-low-target-sdk-block ...`. Không phát hành qua Google Play.

## Shizuku (tùy chọn)

Có Shizuku thì app tự bật lại Autostart (AppOps `10008` và `10053`) cho chính nó, các dịch vụ push và Protected apps. Không có Shizuku, mọi chức năng còn lại vẫn chạy như bình thường.

- Thẻ **Autostart automation** cho biết trạng thái: **Needs setup** (chưa cài, chưa chạy hoặc chưa cấp quyền), **Off** hoặc **On**. Khi Shizuku sẵn sàng, bấm thẻ để bật/tắt.
- Khi bật, sau mỗi lần kiểm tra/sửa thành công, app chạy `appops set <package> 10008|10053 allow` qua Shizuku (quyền shell). Tên package được kiểm tra định dạng trước khi ghép lệnh; app không chạy lệnh nào khác.
- Shizuku không root mất khi khởi động lại máy; cần khởi động lại bằng Wireless debugging (Android 11+) hoặc ADB. Shizuku có tùy chọn tự chạy khi khởi động nhưng cần Wi-Fi lúc đó; thêm Shizuku vào **Protected apps** để HyperOS ít dừng nó hơn.
- Phần lệnh được kiểm tra bằng unit test và bằng `appops` qua ADB trên Redmi K70 Pro (HyperOS 3). Việc tự bật lại lâu dài sau khi HyperOS tắt Autostart, và các ROM khác, chưa được kiểm chứng.

## Cập nhật

**Advanced options → Check for updates** hỏi bản phát hành mới nhất trên GitHub Releases của repo; app cũng tự kiểm tra tối đa một lần mỗi 24 giờ khi mở. Có bản mới thì thẻ trạng thái hiện banner; chọn **Download and install**.

- Chỉ tải từ `github.com` qua HTTPS. App yêu cầu bản phát hành có file `.apk` kèm SHA-256 do GitHub công bố (trường `digest`), tải xong đối chiếu rồi mới cài; thiếu checksum hoặc sai checksum thì không cài.
- Việc cài do Android thực hiện và xin xác nhận. Android chỉ chấp nhận bản cập nhật ký bằng **cùng khóa** với bản đang cài, nên phải giữ cố định khóa ký phát hành. Cần cho phép "Cài đặt ứng dụng không rõ nguồn" cho HyperOS Custom nếu hệ thống hỏi.
- Quyền thêm: `INTERNET` và `REQUEST_INSTALL_PACKAGES`. Phần tải và cài chưa được thử trọn vẹn với một bản phát hành thật.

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

Application ID mới không tự nhập cấu hình bản gốc. Nếu cài song song, tắt service bản gốc để tránh hai app cùng ghi whitelist. Mã nguồn: https://github.com/BuiHung1612/HyperOS-Custom.

## Nguồn gốc và giấy phép

Fork từ FCMGuard-HyperOS, tác giả gốc Yijie Gao (ReedGAOOO), nền tảng commit `399af21`. Các thay đổi và định hướng HyperOS Custom thuộc HUNGBUI / Slowbuild. Giữ thông báo bản quyền gốc cùng giấy phép MIT trong [LICENSE](LICENSE).

Tài liệu điều tra nền tảng: https://github.com/dingwen07/hyperos-fcm-fix
