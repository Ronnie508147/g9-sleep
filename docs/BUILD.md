# 构建与发布

## 在本地构建

准备 JDK 17、Android SDK Platform 36、Build Tools 36.0.0。可在 Android Studio 的 SDK Manager 安装。设置 `JAVA_HOME` 和 `ANDROID_HOME`，也可以用未提交的 `local.properties` 指定 `sdk.dir`。首次构建需要访问 Gradle、Google Maven、Maven Central 和 JitPack。JitPack 只用于两个指定的调试配对依赖。Gradle Wrapper 已固定发行包校验值。

在项目根目录执行以下命令。Windows 请用 `gradlew.bat`，两个辅助脚本需要 Bash。

```sh
./gradlew testBasicDebugUnitTest testAdvancedDebugUnitTest
./gradlew lintBasicDebug lintAdvancedDebug assembleDebug assembleRelease
./scripts/check-apks.sh
```

最后一步要求设置 `ANDROID_HOME` 或 `ANDROID_SDK_ROOT`，并安装 unzip。它会检查两版 APK 的包名、权限、DEX 和调试签名。CI 只构建、测试和检查，不上传 APK，不使用发布密钥。

| 目标 | 文件及包名 |
| --- | --- |
| 基础调试版 | `app/build/outputs/apk/basic/debug/app-basic-debug.apk` · `app.local.g9sleep.basic` |
| 进阶调试版 | `app/build/outputs/apk/advanced/debug/app-advanced-debug.apk` · `app.local.g9sleep` |
| 发布版 | `app/build/outputs/apk/<edition>/release/app-<edition>-release-unsigned.apk` |

调试版可以安装测试，发布版须先签名。Android 要求同包名升级时签名一致。自行编译的 APK 通常无法覆盖其他人签名的版本。卸载会清空原备份，不要为了试用直接卸载已有版本。

## 用电脑启动进阶服务

仅适用已安装进阶版的 TB323FU 主用户。使用可信电脑和自己的平板，安装 [Platform Tools](https://developer.android.com/tools/releases/platform-tools)，先在系统中完成授权。优先使用无线 ADB，避免第二个 USB 口影响手柄。

```sh
adb devices -l
./scripts/start-adb.sh
# 有多台设备时，明确指定 adb devices 列出的目标
./scripts/start-adb.sh DEVICE_SERIAL
```

脚本只启动已安装应用中的本地服务，不负责配对或安装。可用环境变量 `ADB` 指向 adb 可执行文件。启动后回到应用检查状态，再断开电脑。退出请用「结束服务」。

## 目录

- `app/src/main` 包含共享的前台界面、USB 设备识别、灯光与手感设置、背键映射、手柄测试、震动测试、多套配置和备份。
- `app/src/basic` 只提供轻量入口，构建时不引入 Shizuku。
- `app/src/advanced` 包含本机 ADB 配对与启动、开机接收、Shizuku、Shell 进程、受权限保护的 Binder 桥、USB 暂停与恢复、保持连接调灯和静默连接入口。
- `app/src/test` 与 `app/src/testAdvanced` 分别测试共享逻辑和进阶功能。硬件验证步骤见[测试记录](TESTING.md)。

## 替换配对依赖

进阶版使用的 spake2-android 由 libadb-android 引入。如需替换，用[对应库的源码](https://github.com/MuntashirAkon/spake2-java/tree/2.2.1)构建兼容的 AAR，放到本地 `app/libs/spake2-android.aar`。将 `app/build.gradle` 中 libadb-android 的一行替换为以下内容，重新执行上面的测试、构建和签名步骤。用不同签名测试时请使用单独的测试设备，以免丢失原有备份。

```groovy
advancedImplementation('com.github.MuntashirAkon:libadb-android:3.1.1') {
    exclude group: 'com.github.MuntashirAkon.spake2-java', module: 'spake2-android'
}
advancedImplementation files('libs/spake2-android.aar')
```

## 发布清单

1. 修改 `app/build.gradle` 的版本号并递增 versionCode，更新变更记录。用干净检出运行以上检查。
2. 在 Android Studio 的 Generate Signed Bundle / APK 中选 APK，选对应 release 变体，用仓库外的密钥签名。也可用 SDK 的 apksigner 对上述未签名文件签名。勿在源文件、命令行参数或 CI 日志里存放密码。备份自己的密钥，后续保持签名一致。
3. 用 `apksigner verify --verbose --print-certs 文件名.apk` 校验两份 APK，使用 `shasum -a 256 *.apk > SHA256SUMS.txt` 生成摘要。先安装到测试设备验证，再附到 GitHub Release。
4. 同时提供本仓库源码、许可和 [spake2-java 2.2.1 源码](https://github.com/MuntashirAkon/spake2-java/archive/refs/tags/2.2.1.zip)。不要附带开发电脑上的 SDK、签名密钥、ADB 文件、厂商应用或个人日志。在发行说明里列出已测硬件，说明双口影响和自动关灯的写入风险。

## 1.9.2-preview.3 构建记录

标签为 `v1.9.2-preview.3`，版本码 33。此次仅发布进阶测试版，沿用 Y700 五代实机验证的签名 APK。对应源码包为 `g9-sleep-1.9.2-preview.3-source.zip`。下载后可按 `SHA256SUMS.txt` 校验。

## 1.9.1 构建记录

两版版本码均为 30。标签为 `v1.9.1`，源码包为 `g9-sleep-1.9.1-source.zip`。进阶版保留实机试用的签名 APK，基础版使用同次构建产物签名。下载后可按 `SHA256SUMS.txt` 校验。

## 1.9.0 构建记录

基础版和进阶版版本码均为 23。对应标签为 `v1.9.0`，源码包为 `g9-sleep-1.9.0-source.zip`，内含构建脚本及许可文件。进阶版使用的 spake2-java 对应源码随包提供。签名材料不包含在源码包内。

## 1.8.1 构建记录

两版保留测试时的签名 APK，版本号为 1.8.1，versionCode 为 15。用独立的干净源码目录重新构建，与发布包逐项比对，只有签名文件和构建时的版本控制元数据不同。请使用标签 `v1.8.1` 获取对应源码。

## 1.7.0 构建记录

发布 APK 在提交前构建，保留了实机测试用的原始签名文件。Android 构建工具写入的版本控制元数据指向构建时的上一次提交。对应源码请使用标签 `v1.7.0`。独立检出的构建与签名 APK 逐项比对，除签名和版本控制元数据外，代码与资源内容一致。
