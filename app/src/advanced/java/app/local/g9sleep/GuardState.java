package app.local.g9sleep;

/** A saved opt-in is separate from both the Android binding and the running notification. */
enum GuardState {
  OFF,
  NO_SHORTCUT,
  NO_ACCESS,
  CONFLICT,
  NO_NOTIFICATION,
  WAITING,
  READY;

  static GuardState evaluate(
      boolean requested,
      boolean wanted,
      boolean authorized,
      boolean conflict,
      boolean notifications,
      boolean connected) {
    if (!requested) return OFF;
    if (!wanted) return NO_SHORTCUT;
    if (conflict) return CONFLICT;
    if (!authorized) return NO_ACCESS;
    if (!notifications) return NO_NOTIFICATION;
    return connected ? READY : WAITING;
  }

  // A sticky service may be restarted before Android has rebound the key filter.
  boolean canRun() {
    return this == READY || this == WAITING;
  }

  String description(boolean active) {
    return switch (this) {
      case OFF -> "开启后显示常驻通知。关闭保护仍可使用快捷键。";
      case NO_SHORTCUT -> "保护已暂停，请先开启快捷键。";
      case NO_ACCESS -> "保护已暂停，请先开启按键服务。";
      case CONFLICT -> "保护已暂停，请先关闭旧返回助手。";
      case NO_NOTIFICATION -> "请在「应用信息」中允许通知，并开启「手柄快捷键」通知。";
      case WAITING -> "已记住设置，等待系统连接按键服务。";
      case READY -> active ? "后台保护运行中。" : "后台保护尚未启动，可重新打开助手再试。";
    };
  }
}
