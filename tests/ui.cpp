#define UI_TEST
#define BRIDGE "/missing"
#include "../src/main.cpp"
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
  Window w;
  w.show();
  app.processEvents();
  w.grab().save("preview.png");
  if (w.grid->count() != 8 || w.password->echoMode() != QLineEdit::Password)
    return 1;
  w.search->setText("carsi");
  if (w.grid->count() != 1)
    return 2;
  w.search->setText("不存在");
  if (!w.empty->isVisible())
    return 3;
  w.search->clear();
  if (w.grid->count() != 8)
    return 4;
  for (auto site : sites)
    if (!QUrl(site.url).host().endsWith(".tyut.edu.cn") ||
        QUrl(site.url).scheme() != "https")
      return 5;
}
