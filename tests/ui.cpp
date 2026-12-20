#define UI_TEST
#define BRIDGE "/missing"
#include "../src/main.cpp"
#include <QTest>
int main(int argc, char **argv) {
  QApplication app(argc, argv);
  app.setStyle("Fusion");
  using namespace Accounts;
  for (auto op : {Operation::Load, Operation::Save, Operation::Remove}) {
    auto vpn = arguments(Service::Vpn, op),
         academic = arguments(Service::Academic, op);
    if (vpn.last() != "vpn" || academic.last() != "academic" ||
        !vpn.contains("tyut-link") || !academic.contains("tyut-link"))
      return 6;
  }
  QTemporaryDir temp;
  QSettings::setPath(QSettings::NativeFormat, QSettings::UserScope,
                     temp.path());
  Window w;
  const auto &sites = w.sites;
  w.show();
  app.processEvents();
  w.grab().save("preview.png");
  w.resize(390, 844);
  app.processEvents();
  w.grab().save("narrow.png");
  if (w.scroll->horizontalScrollBar()->maximum() != 0 || w.count != 1)
    return 7;
  w.password->setFocus();
  QTest::keyClicks(w.password, "Sample@!321");
  if (!w.password->isEnabled() || w.password->text() != "Sample@!321" ||
      w.password->displayText() == w.password->text())
    return 8;
  w.password->clear();
  w.resize(1050, 745);
  app.processEvents();
  if (w.grid->count() != 9 || w.password->echoMode() != QLineEdit::Password)
    return 1;
  w.search->setText("carsi");
  if (w.grid->count() != 1)
    return 2;
  w.search->setText("不存在");
  if (!w.empty->isVisible())
    return 3;
  w.search->clear();
  if (w.grid->count() != 9)
    return 4;
  for (auto site : sites)
    if (site.url == "http://192.168.200.100/")
      continue;
    else if (!QUrl(site.url).host().endsWith(".tyut.edu.cn") ||
             QUrl(site.url).scheme() != "https")
      return 5;
  QUrl opened;
  w.openUrl = [&](const QUrl &url) {
    opened = url;
    return true;
  };
  w.cards[2]->click();
  if (opened != QUrl(sites[2].url))
    return 11;
  auto star = w.cards[2]->findChild<QToolButton *>("star");
  star->click();
  if (w.grid->itemAtPosition(0, 0)->widget() != w.cards[2])
    return 12;
  star->click();
  if (w.grid->itemAtPosition(0, 0)->widget() != w.cards[0])
    return 13;
}
