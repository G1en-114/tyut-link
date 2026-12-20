#pragma once
#include <QSvgRenderer>
#include <QtWidgets>

inline QIcon glyph(int index, QString color = "#3454d1") {
  static const QStringList paths = {
      "M2 9L12 4L22 9L12 14Z M6 12V17Q12 22 18 17V12 M22 9V16",
      "M3 5Q8 3 12 6Q16 3 21 5V20Q16 18 12 21Q8 18 3 20Z M12 6V21",
      "M3 5H17V19H5Q3 19 3 17Z M17 9H21V17Q21 19 19 19H17 M7 9H13 M7 13H11",
      "M2 9L12 3L22 9Z M5 12V17 M12 12V17 M19 12V17 M3 21H21",
      "M3 4H21V17H3Z M8 21H16 M12 17V21 M7 9L10 12L15 7",
      "M9 14L15 8 M7 10L5 12A5 5 0 0 0 12 19L15 16 M9 8L12 5A5 5 0 0 1 19 "
      "12L17 14",
      "M3 3H10V10H3Z M14 3H21V10H14Z M3 14H10V21H3Z M14 14H21V21H14Z",
      "M12 2L21 6V11Q21 18 12 22Q3 18 3 11V6Z M8 12L11 15L16 9",
      "M2 12A10 10 0 1 0 22 12A10 10 0 1 0 2 12 M2 12H22 M12 2Q3 12 12 22Q21 "
      "12 12 2",
      "M8 10V7A4 4 0 1 1 16 7V10 M5 10H19V21H5Z M12 14V17",
      "M4 21Q4 14 12 14Q20 14 20 21 M8 7A4 4 0 1 0 16 7A4 4 0 1 0 8 7",
      "M4 10A6 6 0 1 0 16 10A6 6 0 1 0 4 10 M15 15L21 21",
      "M2 12Q12 -2 22 12Q12 26 2 12Z M9 12A3 3 0 1 0 15 12A3 3 0 1 0 9 12",
      "M4 5L12 19L20 5 M4 5H12L16 12"};
  QSvgRenderer svg(
      QString(
          "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24'><path "
          "d='%1' stroke='%2' fill='none' stroke-linejoin='round' "
          "stroke-linecap='round' stroke-width='1.8'/></svg>")
          .arg(paths.at(index), color)
          .toUtf8());
  QPixmap pix(64, 64);
  pix.fill(Qt::transparent);
  QPainter p(&pix);
  svg.render(&p);
  return QIcon(pix);
}
class Banner : public QWidget {
public:
  Banner() { setFixedHeight(130); }
  void paintEvent(QPaintEvent *) override {
    QPainter p(this);
    p.setRenderHint(QPainter::Antialiasing);
    QLinearGradient g(0, 0, width(), 130);
    g.setColorAt(0, QColor("#243caa"));
    g.setColorAt(1, QColor("#688df7"));
    p.setBrush(g);
    p.setPen(Qt::NoPen);
    p.drawRoundedRect(rect(), 19, 19);
    QPainterPath clip;
    clip.addRoundedRect(rect(), 19, 19);
    p.setClipPath(clip);
    p.translate(width() - 163, 0);
    p.setBrush(QColor(205, 237, 255, 48));
    p.drawEllipse(39, 17, 127, 127);
    p.setBrush(QColor("#ffda9c"));
    p.drawEllipse(100, 31, 34, 34);
    p.setBrush(QColor("#5876d8"));
    p.drawPolygon(QPolygon{
        {-42, 128}, {35, 79}, {68, 98}, {119, 60}, {185, 94}, {185, 135}});
    p.setPen(QPen(QColor("#c9dafe"), 1.5));
    p.setBrush(QColor("#4964c9"));
    p.drawRect(7, 90, 164, 47);
    p.drawRect(47, 71, 76, 63);
    p.setBrush(QColor("#acccff"));
    p.drawPolygon(QPolygon{{38, 71}, {85, 50}, {132, 71}});
    p.setBrush(QColor("#435fc4"));
    p.drawPolygon(QPolygon{{53, 67}, {85, 54}, {117, 67}});
    p.drawLine(85, 50, 85, 34);
    p.setBrush(QColor("#ffbc94"));
    p.setPen(Qt::NoPen);
    p.drawPolygon(QPolygon{{85, 34}, {103, 38}, {85, 43}});
    p.setBrush(QColor("#ccddff"));
    for (int x = 53; x <= 113; x += 12)
      p.drawRect(x, 77, 4, 44);
    for (int x : {14, 26, 38, 130, 142, 154})
      for (int y : {96, 111})
        p.drawRect(x, y, 5, 9);
    p.drawRect(43, 121, 84, 3);
    p.drawRect(38, 126, 94, 4);
  }
};
inline const char *theme = R"(
 QWidget {font-size:14px;color:#182446;}
 QWidget#window,QWidget#canvas,QScrollArea {background:#f4f6fc;}
 QScrollArea {border:0;}
 QFrame#panel,QPushButton#tile,QTextEdit,QListWidget {background:white;border:1px solid #e3e8f4;border-radius:18px;}
 QLabel {background:transparent;}
 QLabel#heading {font-size:21px;font-weight:bold;}
 QLabel#brand {font-weight:bold;font-size:22px;}
 QLabel#muted {color:#637290;font-size:13px;}
 QLabel#status {font-size:24px;color:white;font-weight:bold;}
 QLabel#eyebrow {font-size:13px;color:#d2e1ff;}
 QLineEdit,QComboBox {background:#f6f8fd;border:1px solid #e5eaf5;border-radius:11px;padding:10px 12px;selection-background-color:#415ed7;}
 QLineEdit:focus,QComboBox:focus {background:white;border:1px solid #4866ed;}
 QLineEdit#search {background:white;}
 QPushButton {border:1px solid #dee4f2;background:white;border-radius:10px;padding:9px 14px;font-weight:500;}
 QPushButton:hover,QPushButton#tile:hover,QPushButton#tile:focus {border-color:#95acf8;background:#f9faff;}
 QPushButton#tile {text-align:left;padding:0;}
 QPushButton#primary {background:#3656d9;color:white;border:0;padding:13px;font-size:16px;font-weight:bold;}
 QPushButton#primary:hover {background:#2946be;}
 QPushButton#link {color:#3254d3;border:0;background:transparent;padding:4px;}
 QPushButton#link:hover {background:#eef2ff;}
 QPushButton:disabled,QLineEdit:disabled {color:#95a1bb;}
 QMenu,QComboBox QAbstractItemView {background:white;color:#182446;selection-background-color:#e3e9ff;selection-color:#203fa8;}
 QMenu::item {padding:10px 24px;}
 QMenu::item:selected,QListWidget::item:hover {background:#edf2ff;}
 QListWidget::item {padding:14px;border-bottom:1px solid #edf0f6;}
 QTextEdit,QListWidget {padding:14px;font-size:16px;}
 )";
