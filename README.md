# TYUT Link · 太理通

面向太原理工大学师生的非官方校园工具，Android 预览版为 0.4.0，Linux 预览版为 0.3.0。两个客户端共用 [校园服务目录](shared/services.tsv)，收藏、账号和课表留在各自设备。

| 功能 | Linux | Android 8.0 及以上 |
| --- | --- | --- |
| 校园网站 | 系统默认浏览器，沿用浏览器会话 | 应用内 WebView |
| 服务目录 | 搜索、星标置顶、右键复制链接 | 搜索、星标置顶、只看收藏 |
| 公开通知 | 前往站点查看 | 本科生院、图书馆、校园官网的原生列表和正文 |
| 课表 | 访问教务平台 | 手动排课、教学周与单双周，首页显示下一门课 |
| 校外接入 | 上游 VPNManager 和 OpenConnect | 依赖手机已有的校园 VPN 或校内网络 |

教学服务管理平台使用内网地址 `http://192.168.200.100/`。请确认接入可信的校园网或校园 VPN 并核对登录页面。其他网络可能使用相同的地址，HTTP 未加密。客户端不会自动提交教务密码。

## Android

进入「通知」选择来源。应用提取公开主页的文章链接并缓存最近一次成功读取的列表。打开过的正文会保存在系统可回收缓存中，图片、附件和交互内容可点「查看原页」。网站结构变化会影响提取结果。

「课表」按星期管理本地课程。点「设置开学周」并选择第一教学周内任一天，客户端按周一计算教学周。添加课程时可选择每周、单周或双周。同一星期、同一时间且周次重合时会提示确认。选择星期后点「添加」，已有课程点开即可编辑或删除。课表不会自动导入教务系统，卸载应用会移除本机数据。应用不向自建服务器上传数据。站点可在应用内 WebView 保留登录会话。

「网络设置」进入手机的 VPN 设置。系统显示 VPN 连接仅说明设备启用了 VPN，无法据此判定校内服务可用。移动端没有内置 OpenConnect。

### 构建 Android 预览包

需要 Kotlin 2.4.0（kotlinc 或本地 Gradle 9.7.1 缓存）、JDK 17 或以上、curl、sha256sum、Android SDK Platform 35 和 Build Tools 35.0.1。将 ANDROID_HOME 设为 SDK 目录后在仓库根目录运行以下命令。

```sh
./android/build.sh
```

构建脚本会运行课表与通知解析测试，下载并校验 jsoup 1.18.3，在 build/android 生成本地预览签名密钥、APK 和签名验证结果。保留密钥以便覆盖安装。预览密钥使用开发密码，请勿作为正式发布密钥或提交到仓库。APK 内 assets/jsoup-LICENSE 包含第三方许可。

独立运行通知提取测试可使用下列命令。

```sh
javac -cp build/android/jsoup.jar -d build/parser android/src/cn/tyutlink/app/Notices.java android/tests/NoticesTest.java
java -cp build/parser:build/android/jsoup.jar cn.tyutlink.app.NoticesTest
```

## Linux

右上角「账号管理」分为校园 VPN 与教务平台。每项独立读取、修改和删除，账号与密码一起存放在桌面系统密钥环。教务账号仅供管理，不会发送给 VPN 或自动填写到浏览器。密钥环不可用时仍可手动输入 VPN 凭据。

在应用菜单打开 TYUT Link。右侧支持 Ctrl+K 搜索学校公开入口，点击后使用默认浏览器打开。左侧选择 VPN1 或 VPN3，手动填写 VPN 账号密码或点击「填入已存账号」，点击登录并连接。系统弹出的 Polkit 授权框用于本机管理员授权，请区分两种密码。断开或正常关闭窗口会结束本次连接。请勿同时运行多个实例或其他使用 tyutvpn 的服务。

- [学校 VPN 说明](https://iadmin.tyut.edu.cn/info/1155/16883.htm)。上游默认认证方法为 ldap_teacher，学生账号兼容性仍需验证。已连接表示进程存活且系统出现 tyutvpn 接口，不保证每个站点可达。
- [学校 CARSI 说明](https://iadmin.tyut.edu.cn/fwzc/CARSI/zqsyCARSIhVPN.htm)。使用 CARSI 前请先断开 VPN。业务系统仍可要求独立登录。
- 本版没有自动分流。VPN 可能改变默认路由和 DNS。首次测试请检查连接前后的普通上网、校内资源访问和断开后的网络恢复。

### 构建与安装

Arch Linux x86_64 需要 Qt 6（含 SVG）、libsecret（secret-tool）、Secret Service 密钥环、支持 Array 的 OpenConnect、vpnc、Python 3、Polkit 和桌面授权代理。构建还需 base-devel、CMake 和 Ninja。在项目根目录执行以下命令生成本地包。

```sh
cd packaging
makepkg -s
```

用系统软件包管理器安装生成的 tyut-connect-0.3.0-1-x86_64.pkg.tar.zst，卸载同名软件包即可移除本项目。未安装时可在项目根目录构建并预览界面。

```sh
cmake -S . -B build -G Ninja -DCMAKE_BUILD_TYPE=Release
cmake --build build
ctest --test-dir build --output-on-failure
./build/tyut-connect
```

预览构建默认查找 /usr/local/lib/tyut-connect/bridge.py，Arch 包使用 /usr/lib/tyut-connect/bridge.py。授权组件必须位于管理员拥有且普通用户不可写的路径。不要以 root 运行图形界面。

## 上游依赖和验证范围

CMake 按固定提交下载 [tyut-vpn4openconnect](https://github.com/QcN3ep/tyut-vpn4openconnect/tree/6e273af0f0007ea68bb8c7ec7a055dd43e9e07f8) 的 Python 模块、证书和许可文件，逐个校验 SHA-256。升级时需同步更新提交号与摘要。源码仓库不复制上游代码。无需运行上游安装脚本、systemd 服务或油猴脚本。

Qt 客户端通过 pkexec 按次启动隔离模式 Python 组件，收到 ready 后经标准输入传入本次凭据。组件调用上游 VPNManager，向桌面仅返回状态，输入管道关闭触发清理。仅在账号管理中明确保存时写入系统密钥环。测试覆盖界面筛选、上游进程管理、无效参数和管道生命周期，模拟 OpenConnect，不涉及真实授权或网关。
