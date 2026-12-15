package com.plugin.finance;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Set;

/** 各市场开市时段判断（不含法定节假日），供自选页轮询与状态栏行情共用 */
public final class MarketHours {

    /** 美股 23/5 时段边界（美东当天的分钟数，2026-12-06 起生效）：
     *  隔夜 21:00-03:55（03:55 撤单、04:00 重开）、盘前 04:00-09:30、常规 09:30-16:00、盘后 16:00-20:00，
     *  每日 20:00-21:00 行业休市 1 小时；交易周自周日 21:00 开市、周五 20:00 收市。 */
    public static final ZoneId US_ZONE = ZoneId.of("America/New_York");
    private static final int US_NIGHT_OPEN = 21 * 60;
    private static final int US_EXT_OPEN = 4 * 60;
    private static final int US_REGULAR_OPEN = 9 * 60 + 30;
    private static final int US_REGULAR_CLOSE = 16 * 60;
    private static final int US_EXT_CLOSE = 20 * 60;

    /** 美股开市时段标签（供 AI 上下文复用，避免两处时段口径漂移） */
    public static final String US_SESSION_OVERNIGHT = "隔夜";
    public static final String US_SESSION_PRE_MARKET = "盘前";
    public static final String US_SESSION_REGULAR = "盘中";
    public static final String US_SESSION_AFTER_HOURS = "盘后";
    public static final String US_SESSION_PAUSE = "休市";
    public static final String US_SESSION_HOLIDAY = "节假日休市";
    public static final String US_SESSION_WEEKEND = "周末休市";

    /** 美股休市日（美东日期，NYSE/Nasdaq 现金股票日历，2026-2027；需逐年更新）。
     *  23/5 规则：节假日白天全程休市，且归属节假日交易日的隔夜时段不开；
     *  节假日落在周一至周四时，当晚 21:00 照常开市（归属次日交易日）。 */
    private static final Set<LocalDate> US_HOLIDAYS = Set.of(
            LocalDate.of(2026, 1, 1),   // 元旦
            LocalDate.of(2026, 1, 19),  // 马丁·路德·金纪念日
            LocalDate.of(2026, 2, 16),  // 华盛顿诞辰
            LocalDate.of(2026, 4, 3),   // 耶稣受难日
            LocalDate.of(2026, 5, 25),  // 阵亡将士纪念日
            LocalDate.of(2026, 6, 19),  // 六月节
            LocalDate.of(2026, 7, 3),   // 独立日（补休）
            LocalDate.of(2026, 9, 7),   // 劳动节
            LocalDate.of(2026, 11, 26), // 感恩节
            LocalDate.of(2026, 12, 25), // 圣诞节
            LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 1, 18),
            LocalDate.of(2027, 2, 15),
            LocalDate.of(2027, 3, 26),
            LocalDate.of(2027, 5, 31),
            LocalDate.of(2027, 6, 18),  // 六月节（补休）
            LocalDate.of(2027, 7, 5),   // 独立日（补休）
            LocalDate.of(2027, 9, 6),
            LocalDate.of(2027, 11, 25),
            LocalDate.of(2027, 12, 24)  // 圣诞节（补休）
    );

    private MarketHours() {}

    public static boolean isOpen(MarketType market) {
        return switch (market) {
            case A -> isAShareOpen();
            case HK -> isHKOpen();
            case US -> isUSOpen();
            case GOLD -> isGoldOpen();
        };
    }

    /** 异动判定用：标的所在市场当日是否处于交易时段（含午间休市，不含盘前/盘后与收盘后） */
    public static boolean isTradingSession(MarketType market) {
        return switch (market) {
            case A -> isAShareSession();
            case HK -> isHKSession();
            case US -> isUSOpen();
            case GOLD -> isGoldOpen();
        };
    }

    /** A 股交易日 9:30-15:00（含 11:30-13:00 午间休市） */
    private static boolean isAShareSession() {
        ZoneId sh = ZoneId.of("Asia/Shanghai");
        DayOfWeek dow = LocalDate.now(sh).getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) return false;
        LocalTime now = LocalTime.now(sh);
        return !now.isBefore(LocalTime.of(9, 30)) && now.isBefore(LocalTime.of(15, 0));
    }

    /** 港股交易日 9:30-16:00（含 12:00-13:00 午间休市） */
    private static boolean isHKSession() {
        ZoneId hk = ZoneId.of("Asia/Hong_Kong");
        DayOfWeek dow = LocalDate.now(hk).getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) return false;
        LocalTime now = LocalTime.now(hk);
        return !now.isBefore(LocalTime.of(9, 30)) && now.isBefore(LocalTime.of(16, 0));
    }

    public static boolean isAShareOpen() {
        ZoneId sh = ZoneId.of("Asia/Shanghai");
        DayOfWeek dow = LocalDate.now(sh).getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) return false;
        LocalTime now = LocalTime.now(sh);
        boolean morning = !now.isBefore(LocalTime.of(9, 30)) && now.isBefore(LocalTime.of(11, 30));
        boolean afternoon = !now.isBefore(LocalTime.of(13, 0)) && now.isBefore(LocalTime.of(15, 0));
        return morning || afternoon;
    }

    public static boolean isHKOpen() {
        ZoneId hk = ZoneId.of("Asia/Hong_Kong");
        DayOfWeek dow = LocalDate.now(hk).getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) return false;
        LocalTime now = LocalTime.now(hk);
        boolean morning = !now.isBefore(LocalTime.of(9, 30)) && now.isBefore(LocalTime.of(12, 0));
        boolean afternoon = !now.isBefore(LocalTime.of(13, 0)) && now.isBefore(LocalTime.of(16, 0));
        return morning || afternoon;
    }

    /** 美股展示口径：仅隔夜与常规时段视为开市（隔夜实时价由新浪隔夜字段提供）；
     *  盘前 / 盘后延长时段未接入行情，按收盘处理（低频轮询、不计异动）。 */
    public static boolean isUSOpen() {
        String session = usSession(ZonedDateTime.now(US_ZONE));
        return US_SESSION_OVERNIGHT.equals(session) || US_SESSION_REGULAR.equals(session);
    }

    /** 美股所处时段（入参须为美东时间）：隔夜 / 盘前 / 盘中 / 盘后 视为开市，
     *  其余返回休市 / 节假日休市 / 周末休市。隔夜时段 21:00-24:00 归属次日交易日。 */
    public static String usSession(ZonedDateTime et) {
        DayOfWeek dow = et.getDayOfWeek();
        int m = et.getHour() * 60 + et.getMinute();
        LocalDate date = et.toLocalDate();
        if (dow == DayOfWeek.SATURDAY) return US_SESSION_WEEKEND;
        if (dow == DayOfWeek.SUNDAY) {
            if (m < US_NIGHT_OPEN) return US_SESSION_WEEKEND;
            return US_HOLIDAYS.contains(date.plusDays(1)) ? US_SESSION_HOLIDAY : US_SESSION_OVERNIGHT;
        }
        if (m >= US_NIGHT_OPEN) {
            if (dow == DayOfWeek.FRIDAY) return US_SESSION_WEEKEND;
            return US_HOLIDAYS.contains(date.plusDays(1)) ? US_SESSION_HOLIDAY : US_SESSION_OVERNIGHT;
        }
        if (m < US_EXT_OPEN) {
            // 00:00-04:00 属隔夜时段（含 03:55 撤单到 04:00 重开的收尾，交易日未变）
            return US_HOLIDAYS.contains(date) ? US_SESSION_HOLIDAY : US_SESSION_OVERNIGHT;
        }
        if (US_HOLIDAYS.contains(date)) return US_SESSION_HOLIDAY; // 节假日白天全程休市
        if (m < US_REGULAR_OPEN) return US_SESSION_PRE_MARKET;
        if (m < US_REGULAR_CLOSE) return US_SESSION_REGULAR;
        if (m < US_EXT_CLOSE) return US_SESSION_AFTER_HOURS;
        return US_SESSION_PAUSE;                                   // 20:00-21:00 每日休市
    }

    public static boolean isGoldOpen() {
        ZoneId sh = ZoneId.of("Asia/Shanghai");
        ZoneId london = ZoneId.of("Europe/London");
        ZonedDateTime now = ZonedDateTime.now(sh);
        DayOfWeek dow = now.getDayOfWeek();
        LocalTime t = now.toLocalTime();
        boolean dst = london.getRules().isDaylightSavings(now.toInstant());
        LocalTime open = dst ? LocalTime.of(6, 0) : LocalTime.of(7, 0);
        LocalTime close = dst ? LocalTime.of(5, 0) : LocalTime.of(6, 0);

        if (dow == DayOfWeek.SUNDAY) return false;
        if (dow == DayOfWeek.SATURDAY) return t.isBefore(close);
        if (dow == DayOfWeek.MONDAY) return !t.isBefore(open);
        return !t.isBefore(open) || t.isBefore(close);
    }

    /** 闭市原因文案（仅 isOpen 为 false 时调用）：区分午间休市 / 结算休市 / 周末休市等 */
    public static String closedReason(MarketType market) {
        switch (market) {
            case A: {
                ZoneId sh = ZoneId.of("Asia/Shanghai");
                DayOfWeek dow = LocalDate.now(sh).getDayOfWeek();
                if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) return "周末休市";
                LocalTime t = LocalTime.now(sh);
                return !t.isBefore(LocalTime.of(11, 30)) && t.isBefore(LocalTime.of(13, 0)) ? "午间休市" : "闭市中";
            }
            case HK: {
                ZoneId hk = ZoneId.of("Asia/Hong_Kong");
                DayOfWeek dow = LocalDate.now(hk).getDayOfWeek();
                if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) return "周末休市";
                LocalTime t = LocalTime.now(hk);
                return !t.isBefore(LocalTime.of(12, 0)) && t.isBefore(LocalTime.of(13, 0)) ? "午间休市" : "闭市中";
            }
            case US: {
                String s = usSession(ZonedDateTime.now(US_ZONE));
                if (US_SESSION_WEEKEND.equals(s)) return "周末休市";
                if (US_SESSION_HOLIDAY.equals(s)) return "节假日休市";
                if (US_SESSION_PRE_MARKET.equals(s)) return "盘前暂停";
                if (US_SESSION_AFTER_HOURS.equals(s)) return "盘后暂停";
                if (US_SESSION_PAUSE.equals(s)) return "休市";
                return "闭市中";
            }
            default: {
                ZoneId sh = ZoneId.of("Asia/Shanghai");
                ZonedDateTime now = ZonedDateTime.now(sh);
                DayOfWeek dow = now.getDayOfWeek();
                LocalTime t = now.toLocalTime();
                boolean dst = ZoneId.of("Europe/London").getRules().isDaylightSavings(now.toInstant());
                LocalTime open = dst ? LocalTime.of(6, 0) : LocalTime.of(7, 0);
                LocalTime close = dst ? LocalTime.of(5, 0) : LocalTime.of(6, 0);
                if (dow == DayOfWeek.SUNDAY) return "周末休市";
                if (dow == DayOfWeek.SATURDAY && !t.isBefore(close)) return "周末休市";
                if (dow == DayOfWeek.MONDAY && t.isBefore(open)) return "周末休市";
                return "结算休市";
            }
        }
    }
}