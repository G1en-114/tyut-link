#pragma once
#include <QWebEngineHistory>
#include <QWebEngineNewWindowRequest>
#include <QWebEngineSettings>
#include <QWebEngineView>
#include <QtNetwork>
#include <QtWidgets>
#include <libxml/HTMLparser.h>
#include <libxml/xpath.h>

struct Entry {
  QString title;
  QUrl url;
};
struct Content {
  QString title, body;
  QList<Entry> links;
  static Content parse(const QByteArray &html, const QUrl &base) {
    Content result;
    auto doc = htmlReadMemory(html.constData(), html.size(), nullptr, "UTF-8",
                              HTML_PARSE_NONET | HTML_PARSE_NOERROR |
                                  HTML_PARSE_NOWARNING);
    if (!doc)
      return result;
    auto ctx = xmlXPathNewContext(doc);
    auto nodes = [ctx](const char *expr) {
      QList<xmlNodePtr> list;
      auto obj = xmlXPathEvalExpression(BAD_CAST expr, ctx);
      if (obj && obj->nodesetval)
        for (int i = 0; i < obj->nodesetval->nodeNr; i++)
          list << obj->nodesetval->nodeTab[i];
      xmlXPathFreeObject(obj);
      return list;
    };
    auto take = [](xmlChar *value) {
      QString s =
          QString::fromUtf8(reinterpret_cast<const char *>(value)).simplified();
      xmlFree(value);
      return s;
    };
    for (auto n : nodes("//title"))
      result.title = take(xmlNodeGetContent(n));
    for (auto n :
         nodes("//*[contains(@class,'v_news_content')]//p | //article//p")) {
      auto s = take(xmlNodeGetContent(n));
      if (!s.isEmpty())
        result.body += s + "\n\n";
    }
    QSet<QUrl> known;
    for (auto n : nodes("//a[@href]")) {
      auto url = base.resolved(QUrl(take(xmlGetProp(n, BAD_CAST "href"))));
      if (url.scheme() != "https" || url.host() != base.host() ||
          !url.userInfo().isEmpty() || url.port(443) != 443 ||
          !url.path().contains("/info/") || known.contains(url))
        continue;
      auto title = take(xmlGetProp(n, BAD_CAST "title"));
      if (title.isEmpty()) {
        auto child = n->children;
        while (child && !xmlStrEqual(child->name, BAD_CAST "h3"))
          child = child->next;
        title = take(xmlNodeGetContent(child ? child : n));
      }
      if (title.size() < 5)
        continue;
      known.insert(url);
      result.links.append({title.left(160), url});
      if (result.links.size() >= 60)
        break;
    }
    xmlXPathFreeContext(ctx);
    xmlFreeDoc(doc);
    return result;
  }
};

class Reader : public QWidget {
  QNetworkAccessManager network;
  QPointer<QNetworkReply> pending;
  QList<Entry> history;
  QLabel *heading = new QLabel, *origin = new QLabel;
  QLineEdit *filter = new QLineEdit;
  QListWidget *list = new QListWidget;
  QTextEdit *article = new QTextEdit;
  QStackedWidget *pages = new QStackedWidget;
  QPushButton *original = new QPushButton("站点原页");
  QWebEngineView *web = nullptr;
  bool fromNative = false;
  std::function<void()> home;

public:
  Reader(std::function<void()> back) : home(back) {
    auto layout = new QVBoxLayout(this);
    auto bar = new QHBoxLayout;
    auto previous = new QPushButton("‹  返回"),
         reload = new QPushButton("刷新"), close = new QPushButton("首页");
    for (auto b : {previous, close})
      bar->addWidget(b);
    bar->addStretch();
    bar->addWidget(reload);
    bar->addWidget(original);
    layout->addLayout(bar);
    heading->setObjectName("heading");
    heading->setTextFormat(Qt::PlainText);
    heading->setWordWrap(true);
    origin->setObjectName("muted");
    origin->setTextFormat(Qt::PlainText);
    origin->setWordWrap(true);
    layout->addWidget(heading);
    layout->addWidget(origin);
    filter->setPlaceholderText("筛选本页标题");
    filter->setClearButtonEnabled(true);
    filter->hide();
    layout->addWidget(filter);
    connect(filter, &QLineEdit::textChanged, this, [this](QString text) {
      for (int i = 0; i < list->count(); i++) {
        auto item = list->item(i);
        item->setHidden(
            !item->text().contains(text.trimmed(), Qt::CaseInsensitive));
      }
    });
    layout->addWidget(pages);
    list->setWordWrap(true);
    list->setHorizontalScrollBarPolicy(Qt::ScrollBarAlwaysOff);
    article->setReadOnly(true);
    pages->addWidget(list);
    pages->addWidget(article);
    connect(close, &QPushButton::clicked, this, [this] { leave(); });
    connect(previous, &QPushButton::clicked, this, [this] {
      if (web && web->history()->canGoBack()) {
        web->back();
        return;
      }
      if (web && fromNative) {
        showNative();
        return;
      }
      if (history.size() <= 1) {
        leave();
        return;
      }
      history.removeLast();
      showNative();
    });
    connect(reload, &QPushButton::clicked, this, [this] {
      if (web)
        web->reload();
      else
        showNative();
    });
    connect(original, &QPushButton::clicked, this, [this] { showWeb(true); });
    connect(list, &QListWidget::itemClicked, this, [this](auto item) {
      open({item->text(), item->data(Qt::UserRole).toUrl()});
    });
    connect(list, &QListWidget::itemActivated, this, [this](auto item) {
      if (pages->currentWidget() == list)
        open({item->text(), item->data(Qt::UserRole).toUrl()});
    });
  }
  void cancel() {
    filter->hide();
    if (pending) {
      auto reply = pending.data();
      pending = nullptr;
      reply->abort();
    }
    if (web) {
      web->stop();
      pages->removeWidget(web);
      delete web;
      web = nullptr;
    }
  }
  void leave() {
    cancel();
    history.clear();
    home();
  }
  void open(Entry entry) {
    history << entry;
    if (entry.url.scheme() == "http")
      showWeb();
    else
      showNative();
  }
  void showWeb(bool fromReader = false) {
    fromNative = fromReader;
    cancel();
    original->hide();
    auto entry = history.last();
    heading->setText(entry.title);
    web = new QWebEngineView;
    web->settings()->setUnknownUrlSchemePolicy(
        QWebEngineSettings::DisallowUnknownUrlSchemes);
    web->setContextMenuPolicy(Qt::NoContextMenu);
    pages->addWidget(web);
    pages->setCurrentWidget(web);
    connect(web->page(), &QWebEnginePage::newWindowRequested, web,
            [this](auto &request) {
              auto scheme = request.requestedUrl().scheme();
              if (request.isUserInitiated() &&
                  (scheme == "http" || scheme == "https"))
                request.openIn(web->page());
            });
    connect(web, &QWebEngineView::urlChanged, web, [this](const QUrl &url) {
      origin->setText(url.toString(QUrl::RemoveUserInfo | QUrl::RemoveQuery |
                                   QUrl::RemoveFragment | QUrl::RemovePath) +
                      (url.scheme() == "http" ? "  ·  HTTP 未加密" : ""));
    });
    connect(web, &QWebEngineView::loadFinished, web, [this](bool ok) {
      if (!ok)
        origin->setText("未能加载页面，请确认校园网或 VPN 已连接后刷新。");
    });
    origin->setText(entry.url.host());
    web->load(entry.url);
  }
  void showNative() {
    cancel();
    original->show();
    auto entry = history.last();
    heading->setText(entry.title);
    origin->setText(entry.url.host());
    pages->setCurrentWidget(article);
    article->setPlainText("正在读取…");
    QNetworkRequest request(entry.url);
    request.setAttribute(QNetworkRequest::RedirectPolicyAttribute,
                         QNetworkRequest::SameOriginRedirectPolicy);
    request.setTransferTimeout(12000);
    auto reply = network.get(request);
    pending = reply;
    connect(reply, &QNetworkReply::readyRead, reply, [reply] {
      if (reply->bytesAvailable() > 4000000)
        reply->abort();
    });
    connect(reply, &QNetworkReply::finished, this, [this, reply] {
      reply->deleteLater();
      if (pending != reply)
        return;
      pending = nullptr;
      if (reply->error() != QNetworkReply::NoError) {
        article->setPlainText(
            "暂时无法读取，请检查网络后刷新，或在应用内查看站点原页。");
        return;
      }
      auto data = Content::parse(reply->readAll(), reply->url());
      if (!data.body.isEmpty()) {
        if (!data.title.isEmpty())
          heading->setText(data.title.left(100));
        article->setPlainText(data.body.trimmed());
        return;
      }
      if (data.links.isEmpty()) {
        showWeb();
        return;
      }
      filter->clear();
      filter->show();
      list->clear();
      for (auto link : data.links) {
        auto item = new QListWidgetItem(link.title, list);
        item->setData(Qt::UserRole, link.url);
      }
      pages->setCurrentWidget(list);
    });
  }
};
