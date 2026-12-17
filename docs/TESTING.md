# Kiểm thử HyperOS Custom

## Trạng thái và phạm vi

Checklist dưới đây dành cho **máy HyperOS thật**, không dùng emulator để kết luận hành vi Xiaomi. Các ca thủ công trong tài liệu này **chưa chạy trong đợt bổ sung test**. Kết quả cũ ở [VERIFICATION.md](VERIFICATION.md) thuộc bản 0.1.0, không chứng minh bản hiện tại hay ROM khác.

JVM test kiểm tra parse/download/checksum/lỗi HTTP và kết nối của UpdateChecker, repair whitelist và health/AppOps. Download test dùng HTTP loopback và thư mục tạm, không truy cập GitHub. HTTPS/host được kiểm tra riêng ở parse; chưa kiểm tra TLS, redirect CDN thực, lỗi `fetchLatest()` với API GitHub hay trình cài APK.

`FcmReconnectTest` là Android instrumentation: ContextWrapper ghi lại Intent và mô phỏng ROM chặn broadcast, không gửi broadcast thật, dùng preferences riêng và xóa sau test. Nó kiểm tra Google/default/multi-provider, ReVanced không fallback và lỗi từng target/action; không chứng minh Google nhận tín hiệu hoặc push đến máy.

Kiểm tra local ngày 2026-12-17: lệnh bên dưới với `clean` và thêm `:app:assembleDebugAndroidTest` đã **BUILD SUCCESSFUL**. **32 JVM test passed** (9 updater, 15 whitelist/config, 8 health), lint **0 errors / 18 warnings**, release APK và instrumentation APK đã build. Năm test FcmReconnect mới chỉ được biên dịch, **chưa chạy** trên máy thật. Cảnh báo lint nằm ở dependency/production (gồm custom Compose lint yêu cầu API lint mới), không xác nhận mọi custom lint rule đều hoạt động.

```sh
./gradlew clean :app:testDebugUnitTest :app:lintDebug :app:assembleRelease
./gradlew :app:assembleDebugAndroidTest
# Chỉ sau khi đã chọn đúng máy thật; lệnh chạy riêng test reconnect:
ANDROID_SERIAL=<serial-may-that> ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.slowbuild.hyperoscustom.FcmReconnectTest
```

Lệnh connected cài debug/test APK; kiểm tra chữ ký và sao lưu cấu hình trước, không gỡ bản production để giải quyết xung đột chữ ký nếu chưa có phương án khôi phục. Không coi assemble test APK là đã chạy instrumentation. Release không có keystore môi trường sẽ là APK unsigned, không dùng để kiểm tra nâng cấp.

## Chuẩn bị và bằng chứng

- [ ] Ghi commit, version, SHA-256 APK, chữ ký, model, Android/API, HyperOS/build ROM, múi giờ, mạng, provider được chọn và package app nhận push.
- [ ] Ghi trạng thái ban đầu: protection, notification, quyền sửa system settings, Autostart guard/provider, chế độ pin, whitelist gốc và các mốc health. Không ghi token FCM/credential vào báo cáo.
- [ ] Dùng app nhận push và sender có quyền trên môi trường test. Mỗi push có message ID và thời gian gửi/nhận; phân biệt sender chấp nhận, provider kết nối, app callback và notification hiển thị. Ghi TTL, priority, payload notification/data, quyền notification và trạng thái app.
- [ ] Chụp UI và kiểm tra dữ liệu/log tương ứng; “Monitoring verified” chỉ xác nhận điều kiện giám sát, không chứng minh giao nhận push. Reconnect thành công chỉ là yêu cầu broadcast đã được gửi theo code.
- [ ] Không force-stop app/provider trong các ca sleep/reboot thông thường: force-stop làm thay đổi semantics của boot/broadcast. Nếu thử force-stop, ghi thành ca riêng.

## Checklist máy thật

| Ca | Các bước | Điều kiện đánh giá và bằng chứng | Kết quả hiện tại |
| --- | --- | --- | --- |
| Reboot, protection bật | Bật protection, chọn provider, ghi whitelist và health; reboot thật; quan sát trước khi mở UI, rồi sau unlock/mở UI | Ghi lúc boot/unlock/service start/check đầu tiên; dữ liệu prefs/service/log, whitelist giữ nguyên entries gốc. Ghi rõ nếu chỉ hồi phục sau mở app; không suy ra direct boot hoạt động từ intent khai báo | Chưa chạy; thời gian phục hồi **chưa đo** |
| Reboot, protection tắt | Tắt protection rồi reboot; quan sát service, notification và whitelist | Service không tự bật lại; không tự sửa whitelist vì boot. Giá trị đã có không mặc định phải bị xóa khi tắt | Chưa chạy |
| Deep sleep tự nhiên | Bật guard, rút sạc/USB, tắt màn hình; để 2 giờ rồi một đêm, không mở app; gửi push có ID ở các thời điểm định trước | Ghi Doze/idle, mạng, battery restriction, log boot/stop/check sau khi nối lại. So sánh push gửi/nhận trước và sau wake; fallback không đánh thức máy nên không đòi timer đúng 30 phút trong sleep | Chưa chạy; thời lượng sống/độ trễ **chưa đo** |
| Doze cưỡng bức (ca riêng) | Nếu được phép dùng ADB, ghi trạng thái deviceidle, force-idle rồi gửi push; unforce/reset sau ca | Chỉ là thử tình huống, không thay thế ngủ tự nhiên; ghi command và trạng thái trước/sau, không để máy mắc chế độ test | Chưa chạy |
| Pin A/B | Cùng ROM/provider/mạng, rút sạc, cùng tải và thời lượng (ví dụ 8 giờ), so protection bật/tắt; lặp và đổi thứ tự | Ghi mức pin đầu/cuối, thời lượng, screen-on, idle, CPU/wakelock và batterystats; báo từng run và độ nhiễu. Không quy CPU tức thời thành pin cả đêm | Chưa chạy; %/giờ và chênh lệch A/B **chưa đo** |
| Push end-to-end | Gửi payload test khi màn hình bật, app nền, màn hình tắt/deep sleep và sau reboot; lặp theo provider Google/ReVanced thực sự hỗ trợ app nhận | Đối chiếu message ID, sender response, callback/notification và timestamp. Tách data/notification, quyền bị chặn, mạng mất rồi hồi phục; chỉ kết luận cho fixture đã chạy | Chưa chạy; tỷ lệ nhận/độ trễ **chưa đo** |
| Autostart provider bị tắt | Ghi trạng thái rồi tắt trong Settings Xiaomi, quay lại app; thử sau idle/reboot | Health không xác nhận xanh khi đọc được disabled/partial; khi ROM không cho đọc phải giữ unknown. App hướng dẫn người dùng, không tự nhận đã sửa Autostart; kiểm tra toggle trong Settings | Chưa chạy; thời gian phát hiện **chưa đo** |
| Autostart guard bị tắt | Tắt Autostart guard, kiểm tra UI, idle và reboot, rồi mở lại app | Phân biệt toggle bị thu hồi với process bị kill; ghi cần mở tay hay không. Không tuyên bố tự phục hồi boot khi ROM chặn | Chưa chạy |
| Thu hồi quyền / whitelist lỗi | Thu hồi quyền ghi; chỉ trên máy test đã sao lưu mới thử key thiếu/rỗng/format lạ và xóa một entry được bảo vệ | Không ghi đè danh sách thiếu/rỗng/lạ; giữ tất cả entries gốc khi repair; health phản ánh lỗi và read-back thực tế | Chưa chạy; độ trễ repair **chưa đo** |

## Kết thúc

- [ ] Khôi phục quyền, Autostart, pin/network/Doze và protection/provider theo trạng thái ban đầu hoặc cấu hình người dùng yêu cầu; không khôi phục cả whitelist cũ đè lên thay đổi mới của hệ thống/app khác.
- [ ] Xóa fixture/preferences riêng, gỡ test APK nếu đã cài; giữ đúng production APK/chữ ký/cấu hình. Không để sender gửi tiếp.
- [ ] Báo PASS/FAIL/NOT RUN từng ca, link log đã che bí mật, các command thực chạy; mọi ô chưa có số liệu ghi **chưa đo**. Không đổi thành PASS chỉ vì unit test/build/lint qua.
