# 来源与授权

G9 Sleep 是面向联想拯救者 G9 2026 的非官方 Android 工具。项目原创代码和原创说明以 [MIT](LICENSE) 发布。下列参考资料、第三方库和商标保留各自的权利与许可。项目与联想、GameSir 及下述参考项目没有隶属关系，不含厂商 APK、固件或固件更新功能。

## 协议资料与测试思路

### [G9 Control documentation by JRobertoMA](https://github.com/JRobertoMA/g9-control-center)

© 2026 JRobertoMA · [上游授权范围](https://github.com/JRobertoMA/g9-control-center/blob/main/LICENSE.md) · [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)

G9 Sleep 的 USB 通信与设置功能参考了文档记载的设备标识、命令字段和实测行为。感谢作者整理[设备识别](https://github.com/JRobertoMA/g9-control-center/blob/main/docs/01-controller-and-connection.md)、[通信协议](https://github.com/JRobertoMA/g9-control-center/blob/main/docs/02-gcm-protocol.md)、[设置](https://github.com/JRobertoMA/g9-control-center/blob/main/docs/03-settings.md)、[背键](https://github.com/JRobertoMA/g9-control-center/blob/main/docs/04-buttons-and-macros.md)及[固件限制](https://github.com/JRobertoMA/g9-control-center/blob/main/docs/05-firmware-issues-and-limitations.md)。

本项目按协议事实独立编写 [Java 通信实现](app/src/main/java/app/local/g9sleep/Lamp.java)和[本机测试记录](docs/G9-2026.md)，未修改或转载原文档。上游的文档许可不涵盖其应用、名称或图标，本项目不分发这些资产。

### [andradereyes / Consolize](https://github.com/andradereyes/Consolize)

临时震动报告的字段顺序和扳机测试方式参考了该项目的 [Gcm.kt](https://github.com/andradereyes/Consolize/blob/main/app/src/main/java/io/github/sudodiego/g9control/Gcm.kt) 和手柄测试思路。上游代码采用 [GNU GPL v3](https://github.com/andradereyes/Consolize/blob/main/LICENSE)。本项目另行编写了 [MotorPulse.java](app/src/main/java/app/local/g9sleep/MotorPulse.java) 和 [VibrationTest.java](app/src/main/java/app/local/g9sleep/VibrationTest.java)，不随包分发 Consolize 的应用或源码。

## 进阶版配对库的源码与替换

进阶版通过 libadb-android 使用 **[spake2-android 2.2.1](https://github.com/MuntashirAkon/spake2-java/tree/2.2.1)**（© 2021 Muntashir Al-Islam）。该库按 [GNU LGPL v3](docs/spake2-LICENSE.txt) 和其引用的 [GNU GPL v3](docs/GPL-3.0.txt) 提供。允许修改库、重新链接应用，以及为调试此类修改进行逆向工程。

1. 在[对应版本的发布页](https://github.com/Ronnie508147/g9-sleep/releases)获取该版 G9 应用源码、`spake2-java-2.2.1-source.zip` 和 `spake2-c-0d15933e5ba3e662cb01245a7ac0dc9fca3eac31.zip`。这两份依赖源码对应 [Java 标签](https://github.com/MuntashirAkon/spake2-java/tree/7615ddd680b990e14513ebb66eac4cb0dbf82464)与其锁定的 [C 子模块](https://github.com/MuntashirAkon/spake2-c/tree/0d15933e5ba3e662cb01245a7ac0dc9fca3eac31)。
2. Java 源码 ZIP 不含子模块内容。将 C 源码包最外层目录内的内容放入 Java 源码树的 `android/src/main/cpp/spake2-c/`，保留子目录结构。也可按上游标签递归检出子模块。
3. 按[替换配对依赖](docs/BUILD.md#替换配对依赖)中的步骤替换 AAR、构建并自行签名。请用测试设备验证，以免不同签名导致已有安装无法直接升级。原生库各文件的版权和许可保留在源码与[许可汇编](THIRD-PARTY-NOTICES.txt)中。

## 其他依赖

| 组件 | 用途与许可 |
| --- | --- |
| [Shizuku API / Provider 13.1.5](https://github.com/RikkaApps/Shizuku-API) | 进阶版服务接口，[MIT](docs/Shizuku-API-LICENSE.txt)，© 2021 RikkaW。使用外部管理器时需另行获取。 |
| [libadb-android 3.1.1](https://github.com/MuntashirAkon/libadb-android/tree/3.1.1) | 进阶版本机调试连接，© 2021 Muntashir Al-Islam。上游提供双许可，这里采用 [Apache 2.0](docs/Apache-2.0.txt)。 |
| [Conscrypt Android 2.10.0](https://github.com/google/conscrypt/tree/2.10.0) | TLS 支持，[许可](docs/Conscrypt-LICENSE.txt)和[声明](docs/Conscrypt-NOTICE.txt)。 |
| [Bouncy Castle 1.81](https://www.bouncycastle.org/) | 进阶版依赖，[许可](docs/BouncyCastle-LICENSE.txt)。 |
| [AndroidX Annotation 1.9.1](https://developer.android.com/jetpack/androidx/releases/annotation)、[Kotlin 标准库](https://github.com/JetBrains/kotlin/tree/master/license)、[JetBrains Java Annotations](https://github.com/JetBrains/java-annotations) | 注解和运行时依赖，适用 [Apache 2.0](docs/Apache-2.0.txt) 及各自上游声明。 |
| Gradle Wrapper 8.13、[JUnit 4.13.2](https://github.com/junit-team/junit4/blob/main/LICENSE-junit.txt) | Gradle Wrapper 用于构建，适用 [Apache 2.0](docs/Apache-2.0.txt)。JUnit 仅用于测试。 |

可下载[第三方许可与版权声明汇编](THIRD-PARTY-NOTICES.txt)。再分发时请一并保留相关许可、署名和对应源码。
