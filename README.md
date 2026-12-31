# TangRen Launcher

定制 Android 平板的桌面 Launcher。平板固件已移除 SystemUI（没有状态栏和导航栏），由本应用提供桌面、全局悬浮球和系统导航。

应用使用系统签名，以 `android.uid.system` 身份运行，只能安装在签名匹配的定制固件上。

完整的原始需求见 [requirement.md](requirement.md)。部分实现已和需求不同，以代码为准。

## 功能

- **桌面**：应用网格（3~10 列）、长按拖拽排序、拖到顶部卸载、隐藏应用。可在“桌面设置 → 桌面 → 外观”中切换亮色、暗黑，或跟随系统。
- **悬浮球**：
  - 单击打开快捷面板：WLAN、蓝牙、音量、亮度、清理后台、闪传、光效、主页、最近任务、锁屏、截图、系统设置。
  - 快速滑动导航：左右滑返回，上滑回主页，下滑打开最近任务。
  - 拖动后自动贴边，3 秒无操作变淡并缩到屏幕边缘。
  - 前台应用在黑名单中时自动隐藏，默认包含腾讯视频、爱奇艺、优酷、哔哩哔哩和 YouTube。
- **边缘返回**：离开桌面后，从屏幕左缘或右缘向内滑动即可返回上一页。滑动时边缘会出现贴边的贝塞尔水滴。桌面首页不启用，避免挡住两侧图标。可在“桌面设置 → 悬浮球”中关闭，并调节水滴的拉出程度和高度。
- **物理旋钮**：旋转移动焦点，单击确认，双击打开或关闭快捷面板。需要开启无障碍服务。
- **氛围灯**：灯带共 12 颗灯，一次写入 12 组 RGB。多种待机光效，并随旋钮操作、应用启动和低电量变化。充电或充满时仍播放所选待机光效。
- **局域网闪传**：同一局域网内的电脑用浏览器上传、预览、下载和删除平板上的文件。

## 局域网闪传

在“桌面设置”或悬浮球面板中开启，然后用电脑浏览器访问界面上显示的地址：`http://<平板 IP>:8080`。

文件按类型存放在内部存储中：

| 类型 | 目录 |
| --- | --- |
| 视频 | `Movies/TangRen` |
| 图片 | `Pictures/TangRen` |
| 音频 | `Music/TangRen` |
| 文档 | `Documents/TangRen` |
| 其他（安装包、压缩包等） | `Download/TangRen` |

> 闪传没有访问口令，同一局域网内的任何人都能访问，不用时请关闭。

## 构建与安装

环境要求：

- JDK 21（Gradle 运行所需）
- Android SDK Platform 37
- 系统签名文件 `keystore/app.keystore`。该文件不在 Git 仓库中，需要单独获取，缺少时无法打包。

```bash
# 构建 debug 包
./gradlew :app:assembleDebug

# 构建 release 包（开启 R8 混淆、代码优化和资源压缩）
./gradlew :app:assembleRelease

# 安装到平板
adb install -r app/build/outputs/apk/debug/app-debug.apk
# 或安装 release 包
adb install -r app/build/outputs/apk/release/app-release.apk

# 运行单元测试
./gradlew :app:testDebugUnitTest
```

release 包的混淆映射在 `app/build/outputs/mapping/release/mapping.txt`，排查崩溃时需要保留对应版本的这份文件。

### 首次安装后的设置

```bash
# 设为默认桌面
adb shell cmd package set-home-activity cn.xxstudy.launcher/.ui.launcher.LauncherActivity
```

旋钮功能需要在“系统设置 → 无障碍”中开启本应用的服务。

### 依赖下载失败

如果网络恢复后仍提示 `Could not resolve all files`，通常是 Gradle 缓存了之前的失败结果，刷新依赖即可：

```bash
./gradlew :app:assembleDebug --refresh-dependencies
```

## 设备分区

以下为 mc80 平板（Android 8.1）的实测值：

| 分区 | 总容量 | 可用 | 说明 |
| --- | --- | --- | --- |
| `/data` | 3.4G | 3.0G | 应用数据和内部存储，闪传文件也存放在这里 |
| `/apd` | 23G | 22G | 大容量数据分区 |

查看分区使用情况：

```bash
adb shell df -h /data /apd
```

清理 `/apd` 中无用的 `tgi` 数据（删除后无法恢复）：

```bash
adb shell "rm -rf /apd/tgi && ls -la /apd && df -h /apd"
```

## 代码结构

技术栈：Kotlin、XML + ViewBinding、协程 / StateFlow、Room、NanoHTTPD。

```text
app/src/main/
├── assets/web/      闪传网页端
└── java/cn/xxstudy/launcher/
    ├── data/        数据库、数据模型和 Repository
    ├── server/      闪传 HTTP 服务与文件存储
    ├── service/     悬浮球服务、旋钮无障碍服务、开机启动
    ├── ui/          桌面、设置、隐藏应用、悬浮球和自定义控件
    └── utils/       按键模拟、前台应用检测、氛围灯、系统状态
```
