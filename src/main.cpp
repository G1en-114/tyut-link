#include "accounts.h"
#include <QtWidgets>

struct Site {
  QString title, category, url;
};
const QList<Site> sites = {
    {"本科生院", "教学 · 教务通知", "https://jwc.tyut.edu.cn/"},
    {"图书馆", "学术 · 文献检索", "https://lib.tyut.edu.cn/"},
    {"校园官网", "资讯 · 学校公告", "https://www.tyut.edu.cn/"},
    {"正版软件", "工具 · WPS 365", "https://iadmin.tyut.edu.cn/fwzc/zbrj.htm"},
    {"校外查阅文献", "学术 · CARSI 与 VPN",
     "https://iadmin.tyut.edu.cn/fwzc/CARSI/zqsyCARSIhVPN.htm"},
    {"信息化服务", "服务 · 账号与网络", "https://iadmin.tyut.edu.cn/"},
    {"VPN 使用指南", "服务 · 远程接入",
     "https://iadmin.tyut.edu.cn/info/1155/16883.htm"},
    {"图书馆校外访问", "学术 · 数据库指南",
     "https://lib.tyut.edu.cn/info/1274/2944.htm"}};

class Window : public QWidget {
public:
  QProcess process;
  QLineEdit *user = new QLineEdit, *password = new QLineEdit,
            *search = new QLineEdit;
  QComboBox *gateway = new QComboBox;
  QLabel *state = new QLabel("尚未连接"), *detail = new QLabel,
         *empty = new QLabel("没有匹配的服务，试试其他关键词");
  QPushButton *action = new QPushButton("登录并连接");
  QGridLayout *grid = new QGridLayout;
  QList<QPushButton *> cards;
  bool stopping = false, failed = false, closing = false, sent = false;
  QElapsedTimer elapsed;
  QTimer tick;
  QString username;
  Window() {
    setWindowTitle("TYUT Connect  ·  太理通");
    resize(960, 650);
    setStyleSheet(R"(
 QWidget {background:#f4f6fa;color:#152e4b;font-size:15px;}
 #panel, #panel QLabel {background:#102e49;color:white;border-radius:18px;}
 #panel QLabel {background:transparent;border-radius:0;}
 #panel #hint {color:#b9cedf;font-size:13px;}
 #panel #status {color:#67ebce;font-weight:700;font-size:26px;}
 #heading {font-size:26px;font-weight:700;}
 #muted {color:#526983;font-size:13px;}
 QLineEdit,QComboBox {border:1px solid #d9e1ea;border-radius:9px;background:white;color:#162f49;padding:10px;selection-background-color:#176b80;}
 QLineEdit:focus,QComboBox:focus {border:1px solid #16a897;}
 QPushButton {background:white;border:1px solid #dfe6ee;border-radius:12px;text-align:left;padding:14px;color:#173958;font-weight:600;}
 QPushButton:hover,QPushButton:focus {border:1px solid #089b89;background:#e9faf6;}
 #primary {background:#62e6c8;border:0;text-align:center;color:#0a3641;font-weight:700;}
 #primary:hover {background:#91f4dd;}
 #primary:disabled {background:#9aafbe;}
 )");
    auto root = new QHBoxLayout(this);
    root->setContentsMargins(24, 24, 24, 24);
    root->setSpacing(30);
    auto panel = new QFrame;
    panel->setObjectName("panel");
    panel->setFixedWidth(312);
    root->addWidget(panel);
    auto left = new QVBoxLayout(panel);
    left->setContentsMargins(24, 26, 24, 24);
    left->setSpacing(11);
    auto label = [](QString s, QString style) {
      auto l = new QLabel(s);
      l->setObjectName(style);
      return l;
    };
    left->addWidget(label("TYUT   /   CONNECT     +", ""));
    left->addSpacing(18);
    state->setObjectName("status");
    left->addWidget(state);
    detail->setObjectName("hint");
    detail->setWordWrap(true);
    detail->setMinimumHeight(48);
    left->addWidget(detail);
    left->addStretch();
    gateway->addItems({"vpn1.tyut.edu.cn", "vpn3.tyut.edu.cn"});
    user->setPlaceholderText("VPN 账号");
    password->setPlaceholderText("VPN 密码");
    password->setEchoMode(QLineEdit::Password);
    left->addWidget(label("接入网关", "hint"));
    left->addWidget(gateway);
    left->addWidget(label("校园 VPN 账号", "hint"));
    left->addWidget(user);
    left->addWidget(password);
    left->addSpacing(6);
    action->setObjectName("primary");
    left->addWidget(action);
    left->addWidget(label("关闭应用将断开 VPN。", "hint"));
    auto fill = new QPushButton("使用已保存的 VPN 账号");
    left->insertWidget(left->indexOf(action), fill);
    connect(fill, &QPushButton::clicked, this, [this, fill] {
      fill->setEnabled(false);
      action->setEnabled(false);
      Accounts::request(this, Accounts::Service::Vpn, Accounts::Operation::Load,
                        [this, fill](bool ok, QString account, QString secret) {
                          action->setEnabled(true);
                          fill->setEnabled(true);
                          if (!ok) {
                            detail->setText(
                                "请在账号管理中保存 VPN 账号或解锁密钥环。");
                            return;
                          }
                          user->setText(account);
                          password->setText(secret);
                          detail->setText("已填入 VPN 账号，点击登录并连接。");
                        });
    });
    connect(&process, &QProcess::stateChanged, this, [fill](auto value) {
      fill->setEnabled(value == QProcess::NotRunning);
    });
    fill->setVisible(available().isEmpty());
    auto right = new QVBoxLayout;
    root->addLayout(right, 1);
    right->setSpacing(14);
    auto header = new QHBoxLayout;
    header->addWidget(label("校园资源", "heading"));
    header->addStretch();
    auto accounts = new QPushButton("账号管理");
    auto menu = new QMenu(accounts);
    for (auto service : {Accounts::Service::Vpn, Accounts::Service::Academic})
      menu->addAction(Accounts::name(service), this, [this, service] {
        Accounts::edit(this, service);
        if (service == Accounts::Service::Vpn &&
            process.state() == QProcess::NotRunning) {
          user->clear();
          password->clear();
        }
      });
    accounts->setMenu(menu);
    header->addWidget(accounts);
    right->addLayout(header);
    right->addWidget(
        label("使用默认浏览器打开，部分服务需要单独登录。", "muted"));
    search->setPlaceholderText("搜索服务或关键词     Ctrl + K");
    search->setClearButtonEnabled(true);
    right->addWidget(search);
    auto shortcut = new QShortcut(QKeySequence("Ctrl+K"), this);
    connect(shortcut, &QShortcut::activated, this, [this] {
      search->setFocus();
      search->selectAll();
    });
    right->addLayout(grid, 1);
    grid->setSpacing(12);
    for (auto site : sites) {
      auto b = new QPushButton(site.title + "   ↗\n" + site.category);
      b->setToolTip(site.url);
      b->setSizePolicy(QSizePolicy::Expanding, QSizePolicy::Expanding);
      b->setCursor(Qt::PointingHandCursor);
      cards << b;
      connect(b, &QPushButton::clicked, this, [this, site] {
        if (!QDesktopServices::openUrl(QUrl(site.url)))
          QMessageBox::warning(this, "无法打开浏览器", site.url);
      });
    }
    right->addWidget(empty);
    right->addWidget(label(
        "太理通    /    非官方客户端                                   v0.1.1",
        "muted"));
    connect(search, &QLineEdit::textChanged, this, &Window::filter);
    filter("");
    connect(action, &QPushButton::clicked, this, &Window::toggle);
    connect(password, &QLineEdit::returnPressed, action, &QPushButton::click);
    connect(&process, &QProcess::readyReadStandardOutput, this, &Window::read);
    connect(&process, &QProcess::errorOccurred, this, [this](auto error) {
      if (error == QProcess::FailedToStart)
        finish(false);
    });
    connect(&process, &QProcess::finished, this, [this](int code, auto status) {
      read();
      finish(code == 0 && status == QProcess::NormalExit && stopping);
    });
    connect(&tick, &QTimer::timeout, this, [this] {
      auto s = elapsed.elapsed() / 1000;
      detail->setText(gateway->currentText() + "  ·  " +
                      QString("%1:%2:%3")
                          .arg(s / 3600, 2, 10, QChar('0'))
                          .arg(s / 60 % 60, 2, 10, QChar('0'))
                          .arg(s % 60, 2, 10, QChar('0')));
    });
    detail->setText("连接后可访问账号有权限的校内资源。");
    if (!available().isEmpty()) {
      state->setText("等待配置");
      detail->setText(available());
      action->setText("查看配置说明");
      password->setEnabled(false);
    }
  }
  QString available() {
    if (!QFileInfo("/usr/bin/openconnect").isExecutable() ||
        !QFileInfo(BRIDGE).isExecutable() ||
        !QFileInfo("/usr/bin/pkexec").isExecutable())
      return "需要安装 OpenConnect、Polkit "
             "和本项目的连接组件。右侧资源可直接使用。";
    return {};
  }
  void filter(QString term) {
    int n = 0;
    for (int i = 0; i < cards.size(); i++) {
      auto b = cards[i];
      grid->removeWidget(b);
      bool match = (b->text() + sites[i].url)
                       .contains(term.trimmed(), Qt::CaseInsensitive);
      b->setVisible(match);
      if (match) {
        grid->addWidget(b, n / 2, n % 2);
        n++;
      }
    }
    empty->setVisible(!n);
  }
  void toggle() {
    if (process.state() != QProcess::NotRunning) {
      stopping = true;
      tick.stop();
      state->setText("正在断开");
      action->setEnabled(false);
      process.closeWriteChannel();
      return;
    }
    if (!available().isEmpty()) {
      QMessageBox::information(
          this, "连接组件",
          available() + "\n\nArch Linux 需要 openconnect、polkit、python "
                        "和桌面授权代理。请参阅项目 README 的安装步骤。");
      return;
    }
    username = user->text().trimmed();
    username.remove(QRegularExpression(
        "@tyut\\.edu\\.cn$", QRegularExpression::CaseInsensitiveOption));
    if (username.isEmpty() || username.contains('@') ||
        password->text().isEmpty()) {
      detail->setText("请填写独立的 VPN 账号和密码。");
      return;
    }
    user->setEnabled(false);
    password->setEnabled(false);
    gateway->setEnabled(false);
    stopping = failed = sent = false;
    state->setText("等待授权");
    detail->setText("请在系统授权窗口中确认本次连接。");
    action->setText("取消连接");
    action->setEnabled(false);
    process.start("/usr/bin/pkexec", {"--disable-internal-agent", BRIDGE});
  }
  void read() {
    while (process.canReadLine()) {
      auto value = QJsonDocument::fromJson(process.readLine())
                       .object()["state"]
                       .toString();
      if (stopping)
        continue;
      if (value == "ready" && !sent) {
        sent = true;
        QJsonObject data{{"username", username},
                         {"password", password->text()},
                         {"gateway", gateway->currentText()}};
        password->clear();
        process.write(QJsonDocument(data).toJson(QJsonDocument::Compact) +
                      "\n");
        action->setEnabled(true);
      } else if (value == "connecting") {
        state->setText("正在连接");
        detail->setText(gateway->currentText());
      } else if (value == "connected") {
        state->setText("已连接");
        action->setText("断开连接");
        elapsed.start();
        tick.start(1000);
        detail->setText(gateway->currentText());
      } else if (value == "error" || value == "timeout") {
        failed = true;
        tick.stop();
        detail->setText(value == "timeout"
                            ? "连接超时，请切换网关重试。"
                            : "连接失败，请检查网络、账号密码和网关。");
      }
    }
  }
  void finish(bool normal) {
    tick.stop();
    password->clear();
    user->setEnabled(true);
    password->setEnabled(true);
    gateway->setEnabled(true);
    action->setEnabled(true);
    action->setText("登录并连接");
    state->setText(normal ? "已断开" : "未连接");
    if (!failed)
      detail->setText(normal ? "校园 VPN 已断开。"
                      : sent ? "连接组件意外退出。"
                             : "未获得系统授权或组件启动失败。");
    if (closing)
      close();
  }
  void closeEvent(QCloseEvent *e) override {
    if (process.state() == QProcess::NotRunning) {
      e->accept();
      return;
    }
    closing = true;
    e->ignore();
    if (!stopping)
      toggle();
  }
};
#ifndef UI_TEST
int main(int argc, char **argv) {
  QApplication app(argc, argv);
  app.setStyle("Fusion");
  Window window;
  window.show();
  return app.exec();
}
#endif
