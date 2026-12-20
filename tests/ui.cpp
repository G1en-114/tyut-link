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
  Window w;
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
  auto fixture = Content::parse(
      "<a href=\"info/1/2.htm\">Test article</a><a "
      "href=\"https://other.example/info/1/2.htm\">Other site</a>",
      QUrl(sites[2].url));
  if (fixture.links.size() != 1 ||
      fixture.links.first().url.host() != "jwc.tyut.edu.cn")
    return 9;
  auto story =
      Content::parse("<div class=\"v_news_content\"><p>Article body</p></div>",
                     QUrl(sites[2].url));
  if (story.body.trimmed() != "Article body")
    return 10;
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
  if (qEnvironmentVariableIsSet("TYUT_LIVE_TEST")) {
    auto list = w.reader->findChild<QListWidget *>();
    w.cards[2]->click();
    if (!QTest::qWaitFor([&] { return list->isVisible() && list->count() > 0; },
                         15000))
      return 11;
    w.grab().save("notices.png");
    qInfo() << "notices" << list->count();
    list->itemActivated(list->item(0));
    auto article = w.reader->findChild<QTextEdit *>();
    if (!QTest::qWaitFor(
            [&] {
              return article->isVisible() && article->toPlainText().size() > 50;
            },
            15000))
      return 12;
    qInfo() << "article length" << article->toPlainText().size();
    w.reader->showWeb();
    auto web = w.reader->findChild<QWebEngineView *>();
    if (!web || !QTest::qWaitFor(
                    [&] {
                      return web->url().host() == "jwc.tyut.edu.cn" &&
                             !web->title().isEmpty();
                    },
                    15000))
      return 13;
    w.reader->leave();
    if (w.stack->currentIndex() != 0)
      return 14;
  }
}
