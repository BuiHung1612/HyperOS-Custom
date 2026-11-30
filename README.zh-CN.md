# HyperOS Custom

由 **HUNGBUI / Slowbuild** 维护的 HyperOS 工具项目。应用包名：`com.slowbuild.hyperoscustom`。

当前模块监控推送服务白名单，支持选择多个推送服务（Google Play services、ReVanced microG）和需要保护的其他应用。它不会猜测空白名单；写入后会读取验证。自启动默认不会自动开启，可选用 Shizuku 自动重新开启。应用内可检查并安装 GitHub Releases 上的新版本（校验 SHA-256）。服务运行和白名单验证不代表推送投递已经通过实机测试。

完整的构建说明、兼容性限制和测试范围请参阅 [README.md](README.md)。本分支保留原项目的 MIT 版权声明，见 [LICENSE](LICENSE)。
