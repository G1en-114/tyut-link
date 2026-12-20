#pragma once
#include <QtWidgets>

namespace Accounts {
inline QString applicationId() {
#ifdef KEYRING_TEST
  static const QString id = "tyut-link-test-" + QUuid::createUuid().toString();
  return id;
#else
  return "tyut-link";
#endif
}
enum class Service { Vpn, Academic };
enum class Operation { Load, Save, Remove };

inline QString name(Service service) {
  return service == Service::Vpn ? "校园 VPN" : "教务平台";
}

inline QStringList arguments(Service service, Operation op) {
  QStringList args;
  if (op == Operation::Save)
    args << "store" << "--label=TYUT Link · " + name(service);
  else
    args << (op == Operation::Load ? "lookup" : "clear");
  args << "application" << applicationId() << "service"
       << (service == Service::Vpn ? "vpn" : "academic");
  return args;
}

using Callback = std::function<void(bool, QString, QString)>;

inline void request(QWidget *owner, Service service, Operation op,
                    Callback callback, QString username = {},
                    QString password = {}) {
  auto p = new QProcess(owner);
  auto complete = [p, op, callback](bool ok) {
    if (p->property("done").toBool())
      return;
    p->setProperty("done", true);
    p->deleteLater();
    QString user, secret;
    if (ok && op == Operation::Load) {
      auto data = QJsonDocument::fromJson(p->readAllStandardOutput()).object();
      user = data["username"].toString();
      secret = data["password"].toString();
      ok = !user.isEmpty() && !secret.isEmpty();
    }
    callback(ok, user, secret);
  };
  QObject::connect(p, &QProcess::finished, owner,
                   [complete](int code, auto status) {
                     complete(code == 0 && status == QProcess::NormalExit);
                   });
  QObject::connect(p, &QProcess::errorOccurred, owner, [complete](auto err) {
    if (err == QProcess::FailedToStart)
      complete(false);
  });
  QTimer::singleShot(30000, p, [p] { p->kill(); });
  p->start("/usr/bin/secret-tool", arguments(service, op));
  if (op == Operation::Save) {
    QJsonObject data{{"username", username}, {"password", password}};
    p->write(QJsonDocument(data).toJson(QJsonDocument::Compact));
  }
  p->closeWriteChannel();
}

inline void edit(QWidget *parent, Service service) {
  QDialog dialog(parent);
  dialog.setWindowTitle(name(service) + " · 账号管理");
  dialog.setMinimumWidth(320);
  auto layout = new QVBoxLayout(&dialog);
  auto note = new QLabel(service == Service::Vpn
                             ? "此账号仅用于连接校园 VPN。"
                             : "教务账号单独保存，平台登录需手动输入。");
  note->setWordWrap(true);
  auto user = new QLineEdit;
  auto password = new QLineEdit;
  user->setPlaceholderText(service == Service::Vpn ? "VPN 账号" : "学号或工号");
  password->setPlaceholderText(name(service) + "密码");
  password->setEchoMode(QLineEdit::Password);
  auto status = new QLabel("正在读取系统密钥环…");
  auto buttons = new QHBoxLayout;
  auto save = new QPushButton("保存至密钥环");
  auto remove = new QPushButton("删除此账号");
  layout->addWidget(note);
  layout->addWidget(user);
  layout->addWidget(password);
  layout->addWidget(status);
  buttons->addWidget(save);
  buttons->addWidget(remove);
  layout->addLayout(buttons);
  auto run = [=, &dialog](Operation op) {
    if (op == Operation::Save &&
        (user->text().trimmed().isEmpty() || password->text().isEmpty())) {
      status->setText("请填写账号和密码。");
      return;
    }
    dialog.setEnabled(false);
    request(
        &dialog, service, op,
        [=, &dialog](bool ok, QString account, QString secret) {
          dialog.setEnabled(true);
          if (!ok) {
            status->setText("未找到条目或密钥环不可用，请检查后重试。");
            return;
          }
          if (op == Operation::Load) {
            user->setText(account);
            password->setText(secret);
            status->setText("已从系统密钥环读取。");
          } else if (op == Operation::Remove) {
            user->clear();
            password->clear();
            status->setText("已从系统密钥环删除。");
          } else {
            dialog.accept();
          }
        },
        user->text().trimmed(), password->text());
  };
  QObject::connect(save, &QPushButton::clicked, &dialog,
                   [run] { run(Operation::Save); });
  QObject::connect(remove, &QPushButton::clicked, &dialog, [&, run] {
    if (QMessageBox::question(&dialog, "删除账号",
                              "确定删除密钥环中的" + name(service) +
                                  "账号和密码？") == QMessageBox::Yes)
      run(Operation::Remove);
  });
  run(Operation::Load);
  dialog.exec();
}
} // namespace Accounts
