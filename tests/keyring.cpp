#define KEYRING_TEST
#include "../src/accounts.h"
using namespace Accounts;
int main(int argc, char **argv) {
  QApplication app(argc, argv);
  QWidget owner;
  auto check = [&](Service service, Operation op, bool expected = true) {
    QEventLoop loop;
    bool passed = false;
    QString key = service == Service::Vpn ? "vpn-test" : "academic-test";
    request(
        &owner, service, op,
        [&](bool ok, QString user, QString secret) {
          passed =
              ok == expected && (!ok || op != Operation::Load ||
                                 (user == key && secret == key + "-dummy"));
          loop.quit();
        },
        key, key + "-dummy");
    loop.exec();
    return passed;
  };
  auto v = Service::Vpn, a = Service::Academic;
  return !(check(v, Operation::Save) && check(a, Operation::Save) &&
           check(v, Operation::Load) && check(a, Operation::Load) &&
           check(v, Operation::Remove) && check(v, Operation::Load, false) &&
           check(a, Operation::Load) && check(a, Operation::Remove));
}
