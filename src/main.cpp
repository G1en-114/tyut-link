#include "accounts.h"
#include "design.h"
#include "reader.h"
#include <QtWidgets>

struct Site {
  QString title, category, url;
};
const QList<Site> sites = {
    {"教学服务管理平台", "校内 · 教务登录", "http://192.168.200.100/"},
    {"图书馆", "学术 · 文献检索", "https://lib.tyut.edu.cn/"},
    {"本科生院", "教务通知", "https://jwc.tyut.edu.cn/"},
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
  QBoxLayout *columns;
  QStackedWidget *stack = new QStackedWidget;
  Reader *reader;
  QScrollArea *scroll = new QScrollArea;
  QFrame *panel = new QFrame;
  int count = 2;
  Window() {
    setWindowTitle("TYUT Link");
    setObjectName("window");
    setStyleSheet(theme);
    resize(1050, 745);
    auto root = new QVBoxLayout(this);
    root->setContentsMargins(0, 0, 0, 0);
    root->addWidget(stack);
    stack->addWidget(scroll);
    scroll->setWidgetResizable(true);
    auto canvas = new QWidget;
    canvas->setObjectName("canvas");
    scroll->setWidget(canvas);
    reader = new Reader([this] { stack->setCurrentIndex(0); });
    stack->addWidget(reader);
    auto label = [](QString text, QString style) {
      auto l = new QLabel(text);
      l->setObjectName(style);
      return l;
    };
    auto outer = new QVBoxLayout(canvas);
    outer->setContentsMargins(22, 16, 22, 22);
    outer->setSpacing(20);
    auto top = new QHBoxLayout;
    outer->addLayout(top);
    auto logo = new QLabel;
    logo->setStyleSheet("background:#3656d9;border-radius:12px;padding:6px;");
    logo->setPixmap(glyph(13, "white").pixmap(27, 27));
    top->addWidget(logo);
    top->addSpacing(4);
    top->addWidget(label("TYUT Link", "brand"));
    top->addStretch();
    auto accounts = new QPushButton(glyph(10), " 账号管理");
    auto menu = new QMenu(accounts);
    for (auto service : {Accounts::Service::Vpn, Accounts::Service::Academic})
      menu->addAction(Accounts::name(service), this,
                      [this, service] { Accounts::edit(this, service); });
    accounts->setMenu(menu);
    top->addWidget(accounts);
    columns = new QBoxLayout(QBoxLayout::LeftToRight);
    columns->setSpacing(24);
    outer->addLayout(columns);
    panel->setObjectName("panel");
    columns->addWidget(panel, 0, Qt::AlignTop);
    auto left = new QVBoxLayout(panel);
    left->setContentsMargins(17, 17, 17, 17);
    left->setSpacing(11);
    auto banner = new Banner;
    auto title = new QVBoxLayout(banner);
    title->setContentsMargins(18, 18, 12, 20);
    title->addWidget(label("校园 VPN", "eyebrow"));
    state->setObjectName("status");
    title->addWidget(state);
    title->addStretch();
    left->addWidget(banner);
    left->addSpacing(4);
    gateway->addItems({"vpn1.tyut.edu.cn", "vpn3.tyut.edu.cn"});
    gateway->setStyleSheet("QComboBox::drop-down {border:none;width:28px;}");
    auto arrow = new QLabel("⌄", gateway);
    arrow->setAttribute(Qt::WA_TransparentForMouseEvents);
    auto gatewayLayout = new QHBoxLayout(gateway);
    gatewayLayout->setContentsMargins(0, 0, 14, 6);
    gatewayLayout->addWidget(arrow, 0, Qt::AlignRight | Qt::AlignVCenter);
    for (int i = 0; i < 2; i++)
      gateway->setItemIcon(i, glyph(8));
    left->addWidget(label("接入网关", "muted"));
    left->addWidget(gateway);
    auto row = new QHBoxLayout;
    row->addWidget(label("VPN 登录", "muted"));
    row->addStretch();
    auto fill = new QPushButton("填入已存账号");
    fill->setObjectName("link");
    row->addWidget(fill);
    left->addLayout(row);
    user->setPlaceholderText("VPN 账号");
    password->setPlaceholderText("VPN 密码");
    user->addAction(glyph(10, "#7081a5"), QLineEdit::LeadingPosition);
    password->addAction(glyph(9, "#7081a5"), QLineEdit::LeadingPosition);
    password->setEchoMode(QLineEdit::Password);
    auto eye =
        password->addAction(glyph(12, "#7081a5"), QLineEdit::TrailingPosition);
    eye->setToolTip("按住查看密码");
    for (auto b : password->findChildren<QToolButton *>())
      if (b->defaultAction() == eye) {
        connect(b, &QToolButton::pressed, this,
                [this] { password->setEchoMode(QLineEdit::Normal); });
        connect(b, &QToolButton::released, this,
                [this] { password->setEchoMode(QLineEdit::Password); });
      }
    left->addWidget(user);
    left->addWidget(password);
    left->addSpacing(3);
    action->setObjectName("primary");
    left->addWidget(action);
    detail->setObjectName("muted");
    detail->setWordWrap(true);
    detail->setMinimumHeight(42);
    left->addWidget(detail);
    connect(fill, &QPushButton::clicked, this, [this, fill] {
      fill->setEnabled(false);
      action->setEnabled(false);
      Accounts::request(
          this, Accounts::Service::Vpn, Accounts::Operation::Load,
          [this, fill](bool ok, QString account, QString secret) {
            action->setEnabled(true);
            fill->setEnabled(true);
            if (!ok) {
              detail->setText("未找到 VPN 账号，请检查账号管理或密钥环。");
              return;
            }
            user->setText(account);
            password->setText(secret);
            detail->setText(available().isEmpty() ? "已填入 VPN 账号。"
                                                  : available());
          });
    });
    connect(&process, &QProcess::stateChanged, this,
            [fill](auto v) { fill->setEnabled(v == QProcess::NotRunning); });
    auto right = new QVBoxLayout;
    right->setSpacing(14);
    columns->addLayout(right, 1);
    right->addWidget(label("校园服务", "heading"));
    search->setObjectName("search");
    search->setPlaceholderText("搜索服务、通知或指南");
    search->addAction(glyph(11, "#7383a4"), QLineEdit::LeadingPosition);
    search->setClearButtonEnabled(true);
    right->addWidget(search);
    right->addLayout(grid);
    grid->setSpacing(12);
    auto shortcut = new QShortcut(QKeySequence("Ctrl+K"), this);
    connect(shortcut, &QShortcut::activated, this, [this] {
      if (stack->currentIndex() == 0) {
        search->setFocus();
        search->selectAll();
      }
    });
    QStringList colors = {"#3455d9", "#0c907f", "#bd6315", "#8041b6", "#2976c8",
                          "#b84772", "#167a8a", "#515cca", "#9a6316"};
    for (int i = 0; i < sites.size(); i++) {
      auto site = sites[i];
      auto b = new QPushButton;
      b->setObjectName("tile");
      b->setAccessibleName(site.title);
      b->setFixedHeight(89);
      b->setSizePolicy(QSizePolicy::Expanding, QSizePolicy::Fixed);
      auto line = new QHBoxLayout(b);
      line->setContentsMargins(15, 10, 15, 10);
      line->setSpacing(12);
      auto icon = new QLabel;
      icon->setFixedSize(46, 46);
      icon->setPixmap(glyph(i, colors[i]).pixmap(24, 24));
      icon->setStyleSheet("border-radius:13px;padding:11px;background:#17" +
                          colors[i].mid(1) + ";");
      line->addWidget(icon);
      auto names = new QVBoxLayout;
      names->setSpacing(4);
      names->setAlignment(Qt::AlignVCenter);
      auto main = label(site.title, "");
      main->setStyleSheet("font-size:16px;font-weight:600;");
      names->addWidget(main);
      names->addWidget(label(site.category, "muted"));
      line->addLayout(names, 1);
      line->addWidget(label("›", "muted"));
      for (auto child : b->findChildren<QLabel *>())
        child->setAttribute(Qt::WA_TransparentForMouseEvents);
      b->setToolTip(site.url);
      cards << b;
      connect(b, &QPushButton::clicked, this, [this, site] {
        if (site.url.startsWith("http:") &&
            QMessageBox::question(
                this, "教学服务管理平台",
                "请确认已接入可信的校园网或校园 VPN。\n192.168.200.100 "
                "使用未加密的 HTTP，其他网络可能指向不同设备。继续访问？",
                QMessageBox::Yes | QMessageBox::No,
                QMessageBox::No) != QMessageBox::Yes)
          return;
        stack->setCurrentWidget(reader);
        reader->open({site.title, QUrl(site.url)});
      });
    }
    right->addWidget(empty);
    right->addStretch();
    for (auto b : findChildren<QPushButton *>())
      b->setCursor(Qt::PointingHandCursor);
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
    detail->setText(available().isEmpty() ? "关闭应用将断开 VPN。"
                                          : available());
  }
  void resizeEvent(QResizeEvent *event) override {
    QWidget::resizeEvent(event);
    bool compact = width() < 925;
    columns->setDirection(compact ? QBoxLayout::TopToBottom
                                  : QBoxLayout::LeftToRight);
    panel->setMinimumWidth(compact ? 0 : 345);
    panel->setMaximumWidth(compact ? QWIDGETSIZE_MAX : 345);
    count = width() < 610 ? 1 : 2;
    filter(search->text());
  }
  QString available() {
    if (!QFileInfo("/usr/bin/openconnect").isExecutable() ||
        !QFileInfo(BRIDGE).isExecutable() ||
        !QFileInfo("/usr/bin/pkexec").isExecutable())
      return "连接需要 OpenConnect、Polkit "
             "和连接组件。校内可直接使用校园服务。";
    return {};
  }
  void filter(QString term) {
    int n = 0;
    for (int i = 0; i < cards.size(); i++) {
      auto b = cards[i];
      grid->removeWidget(b);
      bool match = (sites[i].title + sites[i].category + sites[i].url)
                       .contains(term.trimmed(), Qt::CaseInsensitive);
      b->setVisible(match);
      if (match) {
        grid->addWidget(b, n / count, n % count);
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
