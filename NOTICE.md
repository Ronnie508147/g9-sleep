# 来源与授权

- G9 Sleep 的原创应用代码和说明按 [MIT](LICENSE) 发布。设备品牌与商标归相应权利人所有。项目不包含厂商 APK、固件或固件升级功能。
- USB 协议实现参考 JRobertoMA 的 [G9 Control Center](https://github.com/JRobertoMA/g9-control-center) 中的[设备识别](https://github.com/JRobertoMA/g9-control-center/blob/main/docs/01-controller-and-connection.md)、[设置](https://github.com/JRobertoMA/g9-control-center/blob/main/docs/03-settings.md)和[固件限制](https://github.com/JRobertoMA/g9-control-center/blob/main/docs/05-firmware-issues-and-limitations.md)。原文档采用 [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/)。本项目独立实现，未分发该应用或原文档。
- 进阶版依赖 [Shizuku API 13.1.5](https://github.com/RikkaApps/Shizuku-API)，保留其 [MIT 许可声明](docs/Shizuku-API-LICENSE.txt)。Shizuku 管理器由用户另行获取。
- Gradle Wrapper 8.13 和 AndroidX Annotation 使用 [Apache License 2.0](docs/Apache-2.0.txt)。JUnit 4.13.2 仅用于测试，见 [JUnit 项目许可](https://github.com/junit-team/junit4/blob/main/LICENSE-junit.txt)。
- 进阶版本机调试采用 [libadb-android 3.1.1](https://github.com/MuntashirAkon/libadb-android/tree/3.1.1)，按 [Apache License 2.0](docs/Apache-2.0.txt) 使用。TLS 依赖 [Conscrypt Android 2.10.0](https://github.com/google/conscrypt/tree/2.10.0)，见[许可](docs/Conscrypt-LICENSE.txt)和[声明](docs/Conscrypt-NOTICE.txt)。[Bouncy Castle 1.81](https://www.bouncycastle.org/) 见[许可](docs/BouncyCastle-LICENSE.txt)。
- 进阶版包含未修改的 [spake2-android 2.2.1](https://github.com/MuntashirAkon/spake2-java/tree/2.2.1)，适用 [GNU LGPL v3](docs/spake2-LICENSE.txt) 及 [GNU GPL v3](docs/GPL-3.0.txt)。[对应源码压缩包](https://github.com/MuntashirAkon/spake2-java/archive/refs/tags/2.2.1.zip)随进阶版提供。允许为调试修改过的库而进行逆向工程。替换库后重新构建的方法见[构建说明](docs/BUILD.md)。
