# TYUT Link · 太理通

面向太原理工大学师生的非官方 Linux 桌面客户端。v0.2.0 是本地预览版，尚未完成真实校园网验证。

## 应用内访问

- 本科生院、图书馆等公开站点的可识别通知和正文由 Qt 原生控件显示。支持按标题筛选，图片、附件及复杂排版请查看「站点原页」。站点结构变化可能影响提取。
- 「教学服务管理平台」使用内网地址 `http://192.168.200.100/`。请确认处于可信校园网或校园 VPN 并核对登录页。HTTP 本身未加密，不会自动提交密钥环中的凭据。
- 交互站点、无法提取的页面及「站点原页」使用应用内 Qt WebEngine。当前没有原生课表、成绩接口或 Android 安装包。
- 窄窗口可滚动浏览单栏布局。即使没有安装 VPN 组件也能输入密码、管理账号和阅读公开内容。

## 使用

右上角「账号管理」分为校园 VPN 与教务平台。每项独立读取、修改和删除，账号与密码一起存放在桌面系统密钥环。教务账号仅供管理，不会发送给 VPN 或自动填写到浏览器。密钥环不可用时仍可手动输入 VPN 凭据。

在应用菜单打开 TYUT Link。右侧支持 Ctrl+K 搜索学校公开入口，点击后在应用内访问。左侧选择 VPN1 或 VPN3，手动填写 VPN 账号密码或点击「填入已存账号」，点击登录并连接。系统弹出的 Polkit 授权框用于本机管理员授权，请区分两种密码。断开或正常关闭窗口会结束本次连接。请勿同时运行多个实例或其他使用 tyutvpn 的服务。

- [学校 VPN 说明](https://iadmin.tyut.edu.cn/info/1155/16883.htm)。上游默认认证方法为 ldap_teacher，学生账号兼容性仍需验证。已连接表示进程存活且系统出现 tyutvpn 接口，不保证每个站点可达。
- [学校 CARSI 说明](https://iadmin.tyut.edu.cn/fwzc/CARSI/zqsyCARSIhVPN.htm)。使用 CARSI 前请先断开 VPN。业务系统仍可要求独立登录。
- 本版没有自动分流。VPN 可能改变默认路由和 DNS。首次测试请检查连接前后的普通上网、校内资源访问和断开后的网络恢复。

## 构建与安装

Arch Linux x86_64 需要 Qt 6（含 SVG、WebEngine）、libxml2、libsecret（secret-tool）、Secret Service 密钥环、支持 Array 的 OpenConnect、vpnc、Python 3、Polkit 和桌面授权代理。构建还需 base-devel、CMake 和 Ninja。在项目根目录执行以下命令生成本地包。

```sh
cd packaging
makepkg -s
```

用系统软件包管理器安装生成的 tyut-connect-0.2.0-1-x86_64.pkg.tar.zst，卸载同名软件包即可移除本项目。未安装时可在项目根目录构建并预览界面。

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
