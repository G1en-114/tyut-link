#include "accounts.h"
#include "design.h"
#include <QtWidgets>

struct Site {
  QString title, category, url;
};
QList<Site> catalog() {
  QFile file(":/shared/services.tsv");
  if (!file.open(QIODevice::ReadOnly))
    qFatal("Missing service catalog");
  QList<Site> result;
  while (!file.atEnd()) {
    auto fields = QString::fromUtf8(file.readLine()).trimmed().split('\t');
    if (fields.size() == 3)
      result.append({fields[0], fields[1], fields[2]});
  }
  return result;
}

class Window : public QWidget {
public:
  const QList<Site> sites = catalog();
  QSettings preferences{"TYUT-Link", "desktop"};
  QStringList favorites = preferences.value("favorites").toStringList();
  std::function<bool(const QUrl &)> openUrl = QDesktopServices::openUrl;
  QProcess process;
  QLineEdit *user = new QLineEdit, *password = new QLineEdit,
            *search = new QLineEdit;
  QComboBox *gateway = new QComboBox, *role = new QComboBox;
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
    root->addWidget(scroll);
    scroll->setWidgetResizable(true);
    auto canvas = new QWidget;
    canvas->setObjectName("canvas");
    scroll->setWidget(canvas);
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
    role->setEditable(true);
    role->addItem("ldap_teacher");
    role->setCurrentText(
        preferences.value("vpn_method", "ldap_teacher").toString());
    role->setStyleSheet("QComboBox::drop-down {border:none;width:28px;}");
    auto roleArrow = new QLabel("⌄", role);
    roleArrow->setAttribute(Qt::WA_TransparentForMouseEvents);
    auto roleLayout = new QHBoxLayout(role);
    roleLayout->setContentsMargins(0, 0, 14, 6);
    roleLayout->addWidget(roleArrow, 0, Qt::AlignRight | Qt::AlignVCenter);
    left->addWidget(label("认证方式（默认 ldap_teacher）", "muted"));
    left->addWidget(role);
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
    auto serviceHeader = new QHBoxLayout;
    serviceHeader->addWidget(label("校园服务", "heading"));
    serviceHeader->addStretch();
    serviceHeader->addWidget(label("默认浏览器打开  ·  右键复制链接", "muted"));
    right->addLayout(serviceHeader);
    search->setObjectName("search");
    search->setPlaceholderText("搜索服务或网址    Ctrl + K");
    search->addAction(glyph(11, "#7383a4"), QLineEdit::LeadingPosition);
    search->setClearButtonEnabled(true);
    right->addWidget(search);
    right->addLayout(grid);
    grid->setSpacing(12);
    auto shortcut = new QShortcut(QKeySequence("Ctrl+K"), this);
    connect(shortcut, &QShortcut::activated, this, [this] {
      search->setFocus();
      search->selectAll();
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
      icon->setPixmap(
          glyph(i % colors.size(), colors[i % colors.size()]).pixmap(24, 24));
      icon->setStyleSheet("border-radius:13px;padding:11px;background:#17" +
                          colors[i % colors.size()].mid(1) + ";");
      line->addWidget(icon);
      auto names = new QVBoxLayout;
      names->setSpacing(4);
      names->setAlignment(Qt::AlignVCenter);
      auto main = label(site.title, "");
      main->setStyleSheet("font-size:16px;font-weight:600;");
      names->addWidget(main);
      names->addWidget(label(site.category, "muted"));
      line->addLayout(names, 1);
      auto star = new QToolButton;
      star->setObjectName("star");
      star->setCursor(Qt::PointingHandCursor);
      auto updateStar = [this, site, star] {
        bool saved = favorites.contains(site.url);
        star->setText(saved ? "★" : "☆");
        star->setStyleSheet(saved ? "background:transparent;border:none;color:#"
                                    "df8709;font-size:22px;"
                                  : "background:transparent;border:none;color:#"
                                    "7586ad;font-size:22px;");
        star->setToolTip(saved ? "取消置顶" : "收藏并置顶");
        star->setAccessibleName(star->toolTip() + site.title);
      };
      updateStar();
      line->addWidget(star);
      connect(star, &QToolButton::clicked, this, [this, site, updateStar] {
        if (!favorites.removeAll(site.url))
          favorites.append(site.url);
        preferences.setValue("favorites", favorites);
        updateStar();
        filter(search->text());
      });
      b->setContextMenuPolicy(Qt::CustomContextMenu);
      connect(b, &QWidget::customContextMenuRequested, this,
              [this, b, site](QPoint point) {
                QMenu menu(this);
                auto copy = menu.addAction("复制链接");
                if (menu.exec(b->mapToGlobal(point)) == copy)
                  QApplication::clipboard()->setText(site.url);
              });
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
        if (!openUrl(QUrl(site.url))) {
          QApplication::clipboard()->setText(site.url);
          QMessageBox::information(this, "无法打开默认浏览器",
                                   "已复制链接，可粘贴到浏览器打开。");
        }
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
    if (!QFileInfo("/usr/bin/openconnect").isExecutable())
      return "缺少 OpenConnect，校园服务仍可使用。";
    if (!QFileInfo("/usr/bin/pkexec").isExecutable())
      return "缺少 Polkit 授权组件。";
    if (!QFileInfo(BRIDGE).isExecutable())
      return "请安装 TYUT Link 软件包以启用 VPN。";
    return {};
  }
  void filter(QString term) {
    int n = 0;
    for (auto card : cards)
      grid->removeWidget(card);
    for (bool pinned : {true, false})
      for (int i = 0; i < cards.size(); i++) {
        if (favorites.contains(sites[i].url) != pinned)
          continue;
        auto b = cards[i];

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
    role->setEnabled(false);
    QString method = role->currentText().trimmed();
    if (method.isEmpty())
      method = "ldap_teacher";
    preferences.setValue("vpn_method", method);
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
                         {"gateway", gateway->currentText()},
                         {"method", role->currentText().trimmed().isEmpty()
                                        ? QString("ldap_teacher")
                                        : role->currentText().trimmed()}};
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
    role->setEnabled(true);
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
