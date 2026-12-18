package com.plugin.finance;

import com.intellij.openapi.project.Project;
import com.intellij.openapi.startup.StartupActivity;
import org.jetbrains.annotations.NotNull;

/** IDE 启动后刷新年交易节日历（本地缓存即时生效，联网失败静默回退内置日历） */
public final class MarketCalendarRefreshActivity implements StartupActivity {

    @Override
    public void runActivity(@NotNull Project project) {
        MarketCalendarService.getInstance().refreshIfStale();
    }
}
