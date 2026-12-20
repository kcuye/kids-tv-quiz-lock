package com.ts.launcher;

/**
 * 亮灭屏接收器：单独注册，不套 RECEIVE_BOOT_COMPLETED 权限，
 * 否则系统发 SCREEN_ON/SCREEN_OFF 时会被权限过滤掉。
 * 处理逻辑复用 BootReceiver（内部按 action 区分）。
 */
public class ScreenReceiver extends BootReceiver {
}
