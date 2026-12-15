# AccessX

Android 无障碍模块盒。纯 framework API 手写工程，不依赖 Gradle / AndroidX，
用 aapt2 + javac + d8 + zipalign + apksigner 六步直接出 APK。

当前版本 7.5。清单里不写死版本号，由 `build.sh` 的 `--version-code / --version-name` 注入；CI 按 tag 推导成 `major*1000 + minor*10`（7.5 → 7500），保证覆盖安装时版本号只升不降。

## 功能

- 导入 ZIP 形态的 JS 模块，模块可常驻运行、可开关
- 无障碍服务 + Shizuku 双通道执行命令
- 组件检测器：抓取当前屏幕全部无障碍节点并悬浮标注
- 无障碍悬浮窗：JS 侧可创建任意悬浮层（`FloatWeb` / `JsHub`）
- 导航栏为 WebView 实现的白 / 黑玻璃胶囊，支持拖动翻页
- 设置页内置深色模式（夜间资源 + 运行时配置注入）

## 目录

```
src/java/com/a11ybox/    Java 源码
src/res/                 资源（drawable / layout / values / values-night）
src/assets/nav.html      导航栏玻璃与手势（唯一入口）
build.sh                 构建脚本
libs/api libs/prov libs/aidl   Shizuku 依赖 jar
libs/plat/android.jar    需自备（见下）
modbox.keystore          调试签名，alias modbox，口令 modbox123
```

## 安装包

下载页：<https://github.com/mikuilove1314-alt/AccessX/releases/latest>

Release 里的 `AccessX-vX.Y.apk` 是编译好的安装包，调试签名（CN=ModBox），可直接覆盖安装。
仓库不存放构建产物：推 `v*` tag 时 Actions 会自己编 APK、打包源码，一起挂到该 tag 的 Release。
7.5 执行通道：Shizuku UserService / Shizuku newProcess / Root / 应用身份自动降级，Shizuku 8 秒无响应即切换，
不再让命令卡满 60 秒；通道自检会显示服务端版本与 newProcess 异常原因。

## 源码压缩包

Release 里的 `AccessX-src-vX.Y.zip` 是 CI 由该 tag 源码打包的同版本快照，仓库本身只放源码与构建脚本。

## 自己编译

```
VCODE=7500 VNAME=7.5 bash build.sh
# 或指定本机 JDK / build-tools / android.jar：
JH=/path/to/jdk BT=/path/to/build-tools/34.0.0 PLAT=/path/to/android-35/android.jar bash build.sh
```

`PLAT` 指向任一 API 34 以上的 `android.jar`（清单里用到 `foregroundServiceType="specialUse"`，33 及以下编不过），
`framework.aidl` 缺省取同目录下的文件。产物在 `out/AccessX-<版本>.apk`。


## 构建

1. 准备 JDK 17、Android build-tools 34、platform android-36
2. 把 `android.jar` 放到 `libs/plat/android.jar`，或用 `PLAT=/path/to/android.jar` 指定
3. 可选环境变量：`JH`（JDK 目录）、`BT`（build-tools 目录）
4. 执行 `bash build.sh`，产物在 `out/AccessX-v7.5.apk`

## 说明

签名用的是仓库内调试 keystore，仅用于本地覆盖安装，正式发布请替换。
