package cn.tyutlink.app;

final class EduMenu {
  static final class Item {
    final String title;
    final String desc;
    final String path;
    final int nativeTab; // -1 = WebView, -2 = main schedule tab, >=0 = EduActivity tab

    Item(String title, String desc, String path, int nativeTab) {
      this.title = title;
      this.desc = desc;
      this.path = path;
      this.nativeTab = nativeTab;
    }
  }

  static final class Group {
    final String title;
    final Item[] items;
    Group(String title, Item[] items) {
      this.title = title;
      this.items = items;
    }
  }

  static final Group[] GROUPS = {
      new Group("常用 · 原生离线缓存", new Item[] {
          new Item("本学期课表", "7×11 彩色周表 · 离线", "/Tresources/A1Xskb/XsKbIndex", -2),
          new Item("课程成绩查询", "全部成绩 · 离线缓存", "/Tschedule/C6Cjgl/KccjIndex", 0),
          new Item("考试时间地点", "考场座位 · 离线缓存", "/Tschedule/C5KwBkks/SearchKssjddByXsIndex", 1),
          new Item("方案完成情况", "培养进度 · 离线缓存", "/Tschedule/C6Cjgl/KzxxIndex", 3),
          new Item("尚不及格课程", "当前待补 · 离线缓存", "/Jxgl/Xyyj/SbjgkcxxIndex", 4),
          new Item("曾不及格课程", "历史记录 · 离线缓存", "/Jxgl/Xyyj/CbjgkcxxIndex", 5),
      }),
      new Group("综合查询 · 教室与课表", new Item[] {
          new Item("空闲教室查询", "自习空教室 · 原生", "/Tschedule/Zhcx/KxJasIndex", -3),
          new Item("历年课表", "历史学期课表", "/Tresources/A1Xskb/LnXsKbIndex", -1),
          new Item("教室课表", "按教室查看", "/Tschedule/Zhcx/JasKbAction", -1),
          new Item("实验室课表", "实验排课", "/Tschedule/Zhcx/SysKbAction", -1),
          new Item("班级课表", "按班级查看", "/Tschedule/Zhcx/BjkbAction", -1),
          new Item("实习时间地点", "实践安排", "/Jxgl/Sx/SyxxSearchIndex", -1),
          new Item("教材列表", "教材信息", "/Tschedule/Zhcx/JcxxSearchIndex", -1),
          new Item("模块成绩查询", "按模块统计", "/Tschedule/C6Cjgl/KcsxcjIndex", -1),
          new Item("方案成绩查询", "按方案对照", "/Tschedule/C6Cjgl/FacjIndex", -1),
          new Item("成绩统计分析", "绩点与分布", "/Tschedule/C6Cjgl/XskccjIndex", -1),
      }),
      new Group("选课 · 补考 · 评教", new Item[] {
          new Item("选课列表", "课程选修", "/Tschedule/C4Xkgl/XkXsxkIndex", -1),
          new Item("已选课程列表", "全部已选", "/Tschedule/C4Xkgl/XkXsxkListIndex", -1),
          new Item("本学期已选课程", "当前学期", "/Tschedule/C4Xkgl/XkBxqXsxkListIndex", -1),
          new Item("考试报名", "补考报名", "/Tschedule/C5KwBkks/KsBkxsbmIndex", -1),
          new Item("已报课程列表", "全部报名", "/Tschedule/C5KwBkks/KsBkxsbmxxIndex", -1),
          new Item("本学期已报课程", "当前报名", "/Tschedule/C5KwBkks/KsBkbxqbmxxIndex", -1),
          new Item("学生评教", "教学评价", "/Tevaluation/CJxpgxs/JxpgPjrsjListIndex", -1),
      }),
      new Group("辅修 · 学籍异动 · 反馈", new Item[] {
          new Item("申请辅修", "辅修报名", "/Tresources/A1Pyfa/FxfaXsfxIndex", -1),
          new Item("取消辅修", "退选辅修", "/Tresources/A1Pyfa/FxfaXsfxListIndex", -1),
          new Item("已选辅修列表", "辅修清单", "/Tresources/A1Pyfa/FxfaXsfxListIndex2", -1),
          new Item("保健体育申请", "体育申请", "/SystemManage/SysProcessinstance/SysProcessInstanceIndex_Xsgl?processid=26", -1),
          new Item("缓考申请", "学籍办理", "/SystemManage/SysProcessinstance/SysProcessInstanceIndex_Xsgl?processid=23&ischeck=0", -1),
          new Item("一年级转专业", "大类转专业", "/SystemManage/SysProcessinstance/SysProcessInstanceIndex_Dlzzy?processid=29&ischeck=0&xgjd=225", -1),
          new Item("二年级转专业", "一般转专业", "/SystemManage/SysProcessinstance/SysProcessInstanceIndex_Ybzzy?processid=31&ischeck=0&xgjd=235", -1),
          new Item("休学申请", "学籍异动", "/SystemManage/SysProcessinstance/SysProcessInstanceIndex_Xsgl?processid=17&ischeck=0", -1),
          new Item("复学申请", "学籍异动", "/SystemManage/SysProcessinstance/SysProcessInstanceIndex_Xsgl?processid=18&ischeck=0", -1),
          new Item("修改英文姓名", "个人信息", "/SystemManage/SysProcessinstance/SysProcessInstanceIndex_Xsgl?processid=67&ischeck=0", -1),
          new Item("补修与学分转换", "学分申请", "/SystemManage/SysProcessinstance/SysProcessInstanceIndex_Xsgl?processid=73&ischeck=0", -1),
          new Item("填写意见", "信息员反馈", "/Jxgl/Xxy/XxyTxyjIndex", -1),
          new Item("查看意见", "反馈记录", "/Jxgl/Xxy/XxyCkyjIndex", -1),
      }),
  };
}
