# TYUT Link · 太理通

面向太原理工大学师生的非官方校园工具，**Android 版为 `0.9.8`**，Linux 版为 `0.3.0`。两个客户端共用 [校园服务目录](shared/services.tsv)，收藏、账号、课表和缓存仅保存在各自设备本地。

> 欢迎提 Issue 和 PR，如果觉得好用也欢迎给仓库点个 **Star**！

| 功能 | Android 8.0 及以上 | Linux |
| --- | --- | --- |
| 校园 VPN | 内置 OpenConnect 9.21（`array` 协议，严格 CA 校验，支持 `vpn1` / `vpn3`） | 上游 VPNManager + OpenConnect |
| 课表 | 默认首页 · 7×11 彩色周课表、`日/周` 切换、精确冬夏作息、自动读取当前教学周 | 访问教务平台 |
| 教务系统 | 全部 36 个模块卡片化；高频项原生 UI + 离线缓存（课表、成绩、考试、培养方案、尚/曾不及格、空闲教室） | 访问教务平台 |
| 校园服务与通知 | 发现页合并服务目录（含智慧校园 CAS、超星图书馆、收藏置顶）与公开通知离线阅读 | 默认浏览器打开、搜索、星标置顶 |
| 凭据保护 | Android Keystore（AES-256-GCM），VPN / 教务 / 智慧校园三组账号独立保存 | 桌面系统密钥环（Secret Service） |
| 版本更新 | 「我的 → 检查更新」可选检查 GitHub Releases（不强制更新，可跳过版本） | 手动拉取构建 |

## Android

### 页面布局（4 个底部标签）

1. **课表（默认首页）**：7×11 彩色周网格，自动匹配太理冬夏作息（冬季 10 月–4 月，夏季 5 月–9 月第 5–8 节自动顺延 30 分钟），`[非本周]` 自动置灰，支持 `日 / 周` 视图切换；点击课程弹出圆角详情卡片。刷新课表时自动读取服务器 `currentZc` 计算开学周，无需手动设置。
2. **教务**：顶部蓝色汇总卡片显示离线缓存时间和统计，支持 **一键刷新缓存**（未连接内置 VPN 时会先弹出底部快捷连接面板，连上后自动继续）。
   - **原生离线模块**：本学期课表、课程成绩查询、考试时间地点、方案完成情况、尚不及格课程、曾不及格课程
   - **原生实时查询**：空闲教室查询（默认明向校区 / 当前周次 / 当天星期，支持联动教学楼与节次筛选）
   - **全部其余教务菜单**：历年课表、教室/实验室/班级课表、实习/教材、模块/方案成绩、成绩统计、选课、补考报名、学生评教、辅修与学籍异动申请、意见反馈（携带登录态 Cookie 在应用内 WebView 打开）
3. **发现**：顶部 `服务 | 通知` 切换，包含校园官网、图书馆、本科生院、智慧校园统一认证（CAS）、超星图书馆、正版软件等，支持搜索和收藏置顶。
4. **我的**：内置校园 VPN 登录（默认网关 `vpn1.tyut.edu.cn` / `vpn3.tyut.edu.cn`，认证方式默认 `ldap_teacher`）、三组独立账号管理、可选 GitHub 检查更新、开发者反馈与开源仓库入口。

### 构建 Android 包

需要 Kotlin 2.4.0（`kotlinc` 或本地 Gradle 9.7.1 缓存）、JDK 17+、Android NDK r27d（用于构建 `libtyutvpn.so`）、Android SDK Platform 35 和 Build Tools 35.0.1。

```sh
# 1. 构建 arm64-v8a / x86_64 的 OpenConnect + OpenSSL + libxml2 原生库
./android/native.sh

# 2. 运行单测（TermTest / NoticesTest / RoutesTest / EduClientTest）、16KB 页对齐与 APK 签名验证
./android/build.sh
```

签名密钥位于 `build/android/preview.p12`（已在 `.gitignore` 中忽略，请自行备份以便覆盖安装；切勿提交到仓库或作为正式发布私钥泄露）。

## Linux

右上角「账号管理」分为校园 VPN 与教务平台，独立存放在桌面系统密钥环。右侧支持 `Ctrl+K` 搜索学校入口并调用默认浏览器打开。左侧支持选择 `vpn1` / `vpn3` 与认证方式（默认 `ldap_teacher`）。

```sh
cmake -S . -B build -G Ninja -DCMAKE_BUILD_TYPE=Release
cmake --build build
ctest --test-dir build --output-on-failure
./build/tyut-connect
```

## 说明与致谢

- 校园 VPN 实现基于 [OpenConnect 9.21](https://www.infradead.org/openconnect/)（LGPL-2.1）、OpenSSL 3.5、libxml2 以及 [tyut-vpn4openconnect](https://github.com/QcN3ep/tyut-vpn4openconnect) 的网关配置与证书。
- Android 通知与教务 HTML 解析使用 [jsoup](https://jsoup.org/)。
- 本项目为非官方开源工具，仅在本地处理和缓存数据，不向任何自建服务器上传账号密码或个人数据。
- **开发者反馈**：https://github.com/G1en-114/tyut-link
