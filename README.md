# G9 Sleep · G9 灯光助手与智能休眠

给长期装着 **联想拯救者 G9 2026** 手柄的玩家。可以关掉 Home 标志灯，在屏幕上查看当前模式。搭配 Y700 五代，还可以让手柄随平板熄屏休眠，亮屏后恢复连接和灯光。

**[下载基础版 APK](https://github.com/chenxiaoping0928-png/g9-sleep/releases/download/v1.6.1/G9-basic-1.6.1.apk)**　·　**[下载进阶版 APK](https://github.com/chenxiaoping0928-png/g9-sleep/releases/download/v1.6.1/G9-advanced-1.6.1.apk)**　·　[图文指南](docs/GUIDE.md)　·　[发布记录](https://github.com/chenxiaoping0928-png/g9-sleep/releases)

非官方项目，与联想、GameSir 无隶属关系。界面为简体中文。无需账号、Root 或刷手柄固件。基础版无网络权限。进阶版内置本机无线调试启动功能，可单独安装。

![Y700 五代实机截图，左侧调节 Home 灯，右侧设置自动休眠和待机关灯](docs/advanced.png)

## 选哪个安装包

| 功能 | 基础版 · G9 灯光助手 | 进阶版 · G9 智能休眠 |
| --- | --- | --- |
| v1.6.1 | [G9-basic-1.6.1.apk](https://github.com/chenxiaoping0928-png/g9-sleep/releases/download/v1.6.1/G9-basic-1.6.1.apk) | [G9-advanced-1.6.1.apk](https://github.com/chenxiaoping0928-png/g9-sleep/releases/download/v1.6.1/G9-advanced-1.6.1.apk) |
| Home 亮度、熄灯、备份和恢复 | 支持 | 支持 |
| 界面内显示安卓、Xbox、DS5 模式 | 支持 | 支持 |
| 熄屏暂停 USB 数据，亮屏恢复 | 不包含 | 可选，5 / 20 / 60 秒 |
| 待机自动关灯，亮屏恢复亮度 | 不包含 | 实验功能，默认关闭，记住上次选择 |
| 后台服务和开机启动 | 不包含 | 可选，依赖设备与系统 |
| Shizuku | 无此依赖 | 可选，也可通过本机无线调试或电脑 ADB 启动 |

**只想关灯就选基础版。** 进阶版已包含基础版的功能，装一个就够了。两版可以并存，但备份相互独立。不要让多个软件同时控制手柄。

## 三步开始

1. 下载上方任一 APK，核对 [SHA-256 校验值](https://github.com/chenxiaoping0928-png/g9-sleep/releases/download/v1.6.1/SHA256SUMS.txt) 后安装。也可以[从源码构建](docs/BUILD.md)。
2. 接好手柄，在首页确认「安卓模式」。如需切换，长按「视图 + 菜单」约 2 秒。打开应用，点「读取」并允许 USB 访问。首次读取会备份当前值。
3. 点「熄灯」或把滑杆拉到 0%。一般可以直接退出，设置保存在手柄里。想用灯光看切换提示时调高亮度。

进阶版若需自动休眠，请先打开无线调试，点「本机启动 → 通知栏配对」。确认右侧显示「运行中」后可关闭无线调试。重启后如果服务未运行，请重新打开无线调试并点「已配对，直接启动」。详见[进阶设置与恢复方法](docs/GUIDE.md#进阶版的自动休眠)。**这台平板的两个 USB 口会一起暂停数据。** 使用硬盘、扩展坞、外接屏或升级固件前请暂停休眠。

| 首次使用 | 启动休眠服务 |
| --- | --- |
| ![连接手柄引导](docs/guide.png) | ![本机启动和 Shizuku 两个入口](docs/start.png) |

以上截图来自进阶版 1.6.0，1.6.1 沿用同一界面。

## 支持范围

- Android 13 及以上，要求 USB Host。调灯仅识别安卓模式下的 G9 2026，USB 标识为 `3537:1136`，并校验产品名和配置接口。其他年份、无极版和 G7 未适配。
- 自动休眠限 Y700 五代 `TB323FU`。已在联想原系统 Android 16、ZUXOS 2.0.12.088 测试进阶版。不同系统、固件和 USB 组合可能表现不同。
- **暂停 USB 数据后，平板仍可给手柄供电。**无法保证手柄断电、按手柄键唤醒或特定节电比例。按平板电源键恢复。
- 0% 和 1% 都可能回读为 1%。自动关灯仅在安卓模式、当前亮度回报大于 1% 时工作。每轮最多写两次设置，频繁写入可能影响手柄存储寿命，实际影响未知。平时一直用 0% 的用户无需开启。

## 资料和反馈

[完整使用说明](docs/GUIDE.md) · [实测与限制](docs/TESTING.md) · [构建、签名和发布](docs/BUILD.md) · [贡献指南](CONTRIBUTING.md) · [更新记录](CHANGELOG.md)

[提交问题](https://github.com/chenxiaoping0928-png/g9-sleep/issues/new) 时请注明平板型号、系统版本、手柄型号和模式、应用版本、是否接了其他 USB 设备。请勿公开配对码、设备序列号、个人通知或完整系统日志。

## 许可和致谢

本仓库原创代码采用 [MIT 许可证](LICENSE)。感谢 [G9 Control Center 的协议文档](https://github.com/JRobertoMA/g9-control-center/tree/main/docs) 和 [Shizuku API](https://github.com/RikkaApps/Shizuku-API)。第三方项目保留各自许可，详见[来源与授权](NOTICE.md)。
