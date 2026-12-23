# targetSdk 22: lý do, rủi ro và đường thay thế

> **Kết quả thử 2026-12-23, Redmi K40S, HyperOS OS1.0.15.0 / Android 14:** bản 1.0.7 (targetSdk 24) bị từ chối ghi whitelist với `IllegalArgumentException: You cannot keep your settings in the secure settings`. Bản thử targetSdk 22 cài qua ADB với `--bypass-low-target-sdk-block` ghi và đọc lại được, giữ đủ các mục cũ. Vì vậy 1.0.8 quay về targetSdk 22. Độ bền sau reboot/OTA và push khi ngủ sâu **chưa đo**.

Phân tích ngày 2026-12-17, chỉ tài liệu: **không đổi targetSdk, version hay quyền**. `app/build.gradle` hiện compileSdk 35, minSdk 24, targetSdk 22. Min SDK quy định máy tối thiểu chạy app; target SDK điều khiển các nhánh tương thích và kiểm tra cài đặt, vì vậy minSdk 24 không gỡ chặn target 22.

## Vì sao giữ 22 hiện tại

`SettingsGuard.repair()` dùng `Settings.System.getString/putString` cho key mặc định `MILLET_NO_RESTRICT_APP` của Xiaomi; không dùng Shizuku. `WhitelistGuard` từ chối dữ liệu thiếu/rỗng/lạ, giữ entries cũ, kiểm quyền và đọc lại sau ghi. Quyền `WRITE_SETTINGS` và kiểm tra `canWrite()` là cần thiết nhưng không bảo đảm mọi key riêng đều được phép ghi.

[SettingsProvider AOSP](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/SettingsProvider/src/com/android/providers/settings/SettingsProvider.java) có kiểm tra riêng về quyền và mutation theo target; nhánh legacy cho phép một số mutation ngoài API công khai với cảnh báo, còn target mới có thể ném lỗi. Đây là cơ sở tương thích, **không phải hợp đồng cho key Xiaomi**: ROM có thể đổi tên/key/type, xóa ngoại lệ hoặc từ chối caller. Tăng target rồi chỉ cấp “Modify system settings” không chứng minh repair còn chạy; cần kiểm write + read-back trên từng ROM thật.

## Rủi ro phân phối và bảo trì

- [Android 14](https://developer.android.com/about/versions/14/behavior-changes-all#minimum-target-api-level) chặn cài mới target dưới 23; app đã có khi nâng OS được giữ lại. [Android 15](https://developer.android.com/about/versions/15/behavior-changes-all#minimum-target-api-level) nâng ngưỡng cài lên 24. target 22 nằm dưới cả hai. Không đồng nhất “đã chạy trên máy nâng OS” với “người dùng mới cài được”.
- Android có `adb install --bypass-low-target-sdk-block <apk>` cho kiểm thử. Đây là thao tác máy tính/developer, không phải giải pháp cài thường hay cam kết OEM cho phép. Lỗi có thể là `INSTALL_FAILED_DEPRECATED_SDK_VERSION`; phải lưu kết quả riêng cho cài mới và nâng cấp, PackageInstaller trong app và ADB. Chưa kiểm lại Android 16/ROM hiện tại trong đợt này.
- Target thấp giữ hành vi tương thích cũ, gồm mô hình permission trước runtime; tăng compileSdk không tự bật các bảo vệ theo target. Có rủi ro UX cảnh báo/compatibility và gánh nặng kiểm thử tăng theo OS. Không coi tắt lint `ExpiredTargetSdkVersion` là đã xử lý rủi ro.
- App tự cập nhật vẫn phải qua chính sách cài đặt hệ thống và chữ ký đúng. Download/checksum hợp lệ không bảo đảm cài được. Phân phối ngoài Play không miễn kiểm tra minimum target của Android; nếu phát hành Play phải đánh giá policy hiện hành riêng, tài liệu này không xác nhận đủ điều kiện Play.

## Phương án khả thi và chi phí tương đối

Các mức công là ước lượng phạm vi, **chưa đo/không phải lịch cam kết**; cần một thử nghiệm nhỏ trên ROM mục tiêu trước khi chọn.

| Phương án | Giữ được gì / giới hạn | Chi phí triển khai và vận hành |
| --- | --- | --- |
| Giữ target 22 cho bản legacy ngoài store | Giữ đường ghi đang có trên ROM tương thích; không giải quyết cài mới Android 14+ hoặc ROM đổi policy | Code thấp; hỗ trợ cài qua ADB, cảnh báo và ma trận ROM cao, lặp sau mỗi OTA |
| Target hiện đại, chuyển thành hướng dẫn + health read-only | Cài đặt theo SDK hiện đại; hướng dẫn Autostart/No restrictions trong Settings. Mất tự sửa key nếu không có API hợp lệ; không hứa bảo vệ tương đương | Code vừa: bỏ/khóa chức năng không khả dụng, runtime permission, package visibility, notification/foreground-service và boot migration; QA ROM/OS cao |
| Target hiện đại + thiết lập whitelist một lần bằng ADB shell | Có thể thiết lập trên ROM cho shell ghi key; app không có quyền duy trì liên tục, reboot/OTA/ROM có thể làm mất hiệu lực | Code thấp-vừa cho hướng dẫn/chẩn đoán; công người dùng mỗi máy và hỗ trợ cao. Phải read-modify-write/read-back giữ entries gốc, không phát lệnh ghi danh sách cố định |
| Target hiện đại + helper đặc quyền (root, OEM/platform-signed hoặc privileged integration) | Có thể giữ repair nếu UID/quyền/SELinux/ROM cho phép; root không phù hợp máy không root, OEM cần hợp tác. `WRITE_SECURE_SETTINGS` tự nó không được coi là bảo đảm mở mọi mutation System riêng | Code và security review cao; IPC, whitelist caller, bảo vệ dữ liệu, vòng đời helper và QA mỗi ROM; chi phí phân phối/ký/OEM rất cao |
| Backend shell qua Shizuku (chỉ phân tích, không đưa lại vào app) | Có thể chạy đường shell nếu ROM cho phép; không phải quyền Android thường, wireless debugging cần thiết lập lại sau reboot và không bảo đảm key hỗ trợ | Code/vận hành vừa-cao: IPC/lifecycle, kết nối lại, cấp quyền và fallback. Shizuku đã gỡ; chỉ cân nhắc lại khi có quyết định sản phẩm mới |

Không có public Android API tương đương đã được xác minh cho whitelist Xiaomi. Accessibility/WorkManager/foreground service không tự cấp quyền ghi key riêng hoặc quyền sửa Autostart; chuyển scheduler không giải quyết quyền SettingsProvider. Tách một helper target 22 cũng không tự gỡ chặn cài thấp cho chính helper.

## Bằng chứng cần trước quyết định đổi target

1. Trên máy/ROM thật, thử cài mới và upgrade với chữ ký production ở target hiện tại và candidate; không gỡ dữ liệu người dùng để lấy kết quả thuận lợi.
2. Candidate phải chứng minh quyền, đọc key, ghi an toàn giữ entries gốc, read-back, lỗi bị từ chối, observer, service foreground/background và boot. Không chạy thử mutation trên máy chính khi chưa sao lưu/khôi phục được.
3. Chạy [checklist máy thật](TESTING.md) cho Autostart, ngủ sâu, pin và push end-to-end. Mỗi phiên bản ROM có kết luận riêng; hiện chưa có dữ liệu so sánh candidate, độ bền/pin **chưa đo**.
4. Nếu không chứng minh được đường ghi với target mới, chọn rõ sản phẩm read-only hoặc kênh đặc quyền; không đổi một số Gradle rồi vẫn quảng bá repair như trước.
