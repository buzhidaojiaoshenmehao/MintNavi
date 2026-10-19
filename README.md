# 薄荷导航

原生 Android 横屏地图与模拟导航应用，当前版本 `0.9.1`，包名 `com.usernav.amapdemo`。

## 打开与运行

在 Android Studio 中打开本目录，等待 Gradle 同步后运行 `app` 模块。工程使用独立的 Gradle Wrapper 和本地依赖，不要求其他工程目录存在。

本机可双击 `run-landscape.command`，它会构建应用、启动横屏模拟器并保留已有数据安装。

```sh
./gradlew :app:assembleDebug
./gradlew exportDebugApk
```

导出的安装包为 `dist/amap-demo-debug.apk`，SHA-256 文件位于同目录。

## 目录

```text
app/
  src/main/         应用代码、资源和地图样式
  src/androidTest/  设备检查
  libs/            本地代码依赖
gradle/             Gradle Wrapper
settings.gradle     仅包含 app 模块
```

## 已有功能

- 地图、POI 搜索、收藏、历史及常用地址。
- 驾车多方案、路线偏好、途经点和路线全览。
- 模拟导航、真实车道推荐回调、鹰眼地图、暂停与继续。
- 薄荷清晨、晴空蓝、暖砂日光、月影夜航四套界面与地图配色。
- 三个浅色主题保留立体楼块；夜间使用倾斜视角并隐藏亮色楼块。
- 中文系统语音可用时播报；无语音引擎时显示不可用。

起点固定为上海市中心，当前不读取真实 GPS。导航会话进度不跨进程恢复。

## 构建配置

- JDK 17、Gradle 8.4、Android Gradle Plugin 8.0.2。
- compileSdk / targetSdk 34，minSdk 23，ARM64 / ARMv7。
- 高德合包：`com.amap.api:navi-3dmap-location-search:11.3.100_3dmap11.3.100_loc11.3.000_sea9.8.1`。
- 本地页面组件：`app/libs/page-framework-0.1.0.aar`。

SDK 路径写入本目录的 `local.properties`，由 Android Studio 根据本机安装位置生成。高德配置写入本目录的 `amap.local.properties`，不提交此文件：

```properties
AMAP_ANDROID_KEY=填写自己的 Android 平台 Key
```

也可通过环境变量 `AMAP_ANDROID_KEY` 提供。包名和实际签名须与 Key 绑定一致。

## 两台电脑开发

两台电脑分别克隆仓库，在 Android Studio 中打开工程根目录，使用 JDK 17 和 Android SDK 34。Android Studio 的 Gradle JDK 也应设为 JDK 17；Windows 可使用 `gradlew.bat` 构建，`.command` 脚本用于 macOS。

开始工作前拉取最新提交，完成修改后提交并推送，再切换到另一台电脑。源码、资源、Gradle Wrapper、测试和 `app/libs/` 中的必要依赖随仓库同步；SDK、IDE 设置、构建产物与凭据各机单独配置。

沿用同一个高德 Key 时，两台电脑需要使用同一份开发签名。通过可信渠道单独复制以下三个文件，保留相对于工程根目录的位置：

```text
mintnavi/
  amap.local.properties                高德 Key
  signing.local.properties             签名路径、别名和密码
  .private/amap-demo-debug.keystore     共用的开发签名
```

`signing.local.properties` 中的签名路径使用 `.private/amap-demo-debug.keystore`，相对于工程根目录解析，因此 Windows 和 macOS 都可沿用。无需覆盖另一台电脑的全局 `~/.android/debug.keystore`。这些真实配置和签名文件均已加入忽略规则。

仓库只包含 `amap.local.properties.example` 与 `signing.local.properties.example` 模板。若使用其他 Key 或签名，将模板复制为同名的本地配置文件后填写；没有本地签名配置时，Gradle 使用该电脑默认的调试签名。

复制完毕后同步 Gradle，并验证签名：

```sh
./gradlew :app:signingReport
./gradlew :app:assembleDebug
```

确认两台电脑的 debug SHA1 一致，且包名 `com.usernav.amapdemo` 与高德 Key 的绑定一致。`local.properties` 使用公司电脑自己的 SDK 路径，不从个人电脑复制；首次运行还需在本机创建模拟器或连接 Android 设备。

字体许可保留在 `app/src/main/assets/MaterialIcons-LICENSE.txt`，第三方依赖遵循各自原有授权。本仓库未附加开源许可证。

## 设备检查

在已启用地图服务的设备上运行：

```sh
./run-guidance-tests.command emulator-5556
```

脚本会先备份应用数据，再覆盖安装并执行导航界面与数据检查，不卸载应用。报告位于 `app/build/reports/guidance/`。

页面组件更新时，替换 `app/libs/` 中的对应 AAR 后重新构建即可。
