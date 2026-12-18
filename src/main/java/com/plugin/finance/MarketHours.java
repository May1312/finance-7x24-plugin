package com.plugin.finance;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** 各市场开市时段与节假日判断，供自选页轮询、状态栏行情与 AI 上下文共用。
 *  美股休市日/提前收盘日与黄金休市日按规则逐年推算（不依赖年度维护）；
 *  A 股/港股休市日内置 2026-2027 兜底，由 MarketCalendarService 从国内公开接口拉取并作为补丁合并。 */
public final class MarketHours {

    /** 美股 23/5 时段边界（美东当天的分钟数，2026-12-06 起生效）：
     *  隔夜 21:00-03:55（03:55 撤单、04:00 重开）、盘前 04:00-09:30、常规 09:30-16:00、盘后 16:00-20:00，
     *  每日 20:00-21:00 行业休市 1 小时；交易周自周日 21:00 开市、周五 20:00 收市。
     *  提前收盘日常规 13:00 收市、延长时段 17:00 收市。 */
    public static final ZoneId US_ZONE = ZoneId.of("America/New_York");
    private static final ZoneId SH_ZONE = ZoneId.of("Asia/Shanghai");
    private static final ZoneId HK_ZONE = ZoneId.of("Asia/Hong_Kong");
    private static final ZoneId LONDON_ZONE = ZoneId.of("Europe/London");
    private static final int US_NIGHT_OPEN = 21 * 60;
    private static final int US_EXT_OPEN = 4 * 60;
    private static final int US_REGULAR_OPEN = 9 * 60 + 30;
    private static final int US_REGULAR_CLOSE = 16 * 60;
    private static final int US_EXT_CLOSE = 20 * 60;
    private static final int US_EARLY_REGULAR_CLOSE = 13 * 60;
    private static final int US_EARLY_EXT_CLOSE = 17 * 60;

    /** 美股开市时段标签（供 AI 上下文复用，避免两处时段口径漂移） */
    public static final String US_SESSION_OVERNIGHT = "隔夜";
    public static final String US_SESSION_PRE_MARKET = "盘前";
    public static final String US_SESSION_REGULAR = "盘中";
    public static final String US_SESSION_AFTER_HOURS = "盘后";
    public static final String US_SESSION_PAUSE = "休市";
    public static final String US_SESSION_HOLIDAY = "节假日休市";
    public static final String US_SESSION_WEEKEND = "周末休市";

    /** A 股休市日（北京日期，仅列工作日节假日；2026 按上交所公告，2027 按国务院放假安排推导、
     *  待交易所公告核验；需逐年更新。周末调休上班日仍按周末休市处理）。 */
    private static final Set<LocalDate> A_SHARE_HOLIDAYS = Set.of(
            // 2026：元旦 1/1-1/2、春节 2/16-2/20 与 2/23、清明 4/6、劳动节 5/1 与 5/4-5/5、端午 6/19、中秋 9/25、国庆 10/1-10/2 与 10/5-10/7
            LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2),
            LocalDate.of(2026, 2, 16), LocalDate.of(2026, 2, 17), LocalDate.of(2026, 2, 18),
            LocalDate.of(2026, 2, 19), LocalDate.of(2026, 2, 20), LocalDate.of(2026, 2, 23),
            LocalDate.of(2026, 4, 6),
            LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 4), LocalDate.of(2026, 5, 5),
            LocalDate.of(2026, 6, 19),
            LocalDate.of(2026, 9, 25),
            LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 2), LocalDate.of(2026, 10, 5),
            LocalDate.of(2026, 10, 6), LocalDate.of(2026, 10, 7),
            // 2027：元旦 1/1、春节 2/5 与 2/8-2/12、清明 4/5、劳动节 5/3-5/5、端午 6/9、中秋 9/15、国庆 10/1 与 10/4-10/7
            LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 2, 5), LocalDate.of(2027, 2, 8), LocalDate.of(2027, 2, 9),
            LocalDate.of(2027, 2, 10), LocalDate.of(2027, 2, 11), LocalDate.of(2027, 2, 12),
            LocalDate.of(2027, 4, 5),
            LocalDate.of(2027, 5, 3), LocalDate.of(2027, 5, 4), LocalDate.of(2027, 5, 5),
            LocalDate.of(2027, 6, 9),
            LocalDate.of(2027, 9, 15),
            LocalDate.of(2027, 10, 1), LocalDate.of(2027, 10, 4), LocalDate.of(2027, 10, 5),
            LocalDate.of(2027, 10, 6), LocalDate.of(2027, 10, 7)
    );

    /** 港股休市日（香港日期，HKEX 2026-2027 交易日历；需逐年更新） */
    private static final Set<LocalDate> HK_HOLIDAYS = Set.of(
            LocalDate.of(2026, 1, 1),
            LocalDate.of(2026, 2, 17), LocalDate.of(2026, 2, 18), LocalDate.of(2026, 2, 19),
            LocalDate.of(2026, 4, 3), LocalDate.of(2026, 4, 6), LocalDate.of(2026, 4, 7),
            LocalDate.of(2026, 5, 1), LocalDate.of(2026, 5, 25), LocalDate.of(2026, 6, 19),
            LocalDate.of(2026, 7, 1), LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 19),
            LocalDate.of(2026, 12, 25),
            LocalDate.of(2027, 1, 1),
            LocalDate.of(2027, 2, 8), LocalDate.of(2027, 2, 9),
            LocalDate.of(2027, 3, 26), LocalDate.of(2027, 3, 29), LocalDate.of(2027, 4, 5),
            LocalDate.of(2027, 5, 13), LocalDate.of(2027, 6, 9), LocalDate.of(2027, 7, 1),
            LocalDate.of(2027, 9, 16), LocalDate.of(2027, 10, 1), LocalDate.of(2027, 10, 8),
            LocalDate.of(2027, 12, 27)
    );

    /** 港股半日市（香港日期，仅上午市 9:30-12:00，HKEX 2026-2027 日历）：农历除夕、平安夜、除夕 */
    private static final Set<LocalDate> HK_HALF_DAYS = Set.of(
            LocalDate.of(2026, 2, 16), LocalDate.of(2026, 12, 24), LocalDate.of(2026, 12, 31),
            LocalDate.of(2027, 2, 5), LocalDate.of(2027, 12, 24), LocalDate.of(2027, 12, 31)
    );

    /** 远程日历补丁（来自国内公开接口：A 股节假日 timor.tech、港股节假日及半日市由香港政府 1823 公众假期数据推导） */
    static final class CalendarPatch {
        static final CalendarPatch EMPTY = new CalendarPatch(Set.of(), Set.of(), Set.of());

        final Set<LocalDate> aHolidays;
        final Set<LocalDate> hkHolidays;
        final Set<LocalDate> hkHalfDays;

        CalendarPatch(Set<LocalDate> aHolidays, Set<LocalDate> hkHolidays, Set<LocalDate> hkHalfDays) {
            this.aHolidays = Set.copyOf(aHolidays);
            this.hkHolidays = Set.copyOf(hkHolidays);
            this.hkHalfDays = Set.copyOf(hkHalfDays);
        }

        boolean isEmpty() {
            return aHolidays.isEmpty() && hkHolidays.isEmpty() && hkHalfDays.isEmpty();
        }
    }

    private static volatile CalendarPatch remote = CalendarPatch.EMPTY;

    /** 应用远程日历补丁（与内置日历取并集；传 null 重置为空补丁） */
    static void applyRemoteCalendar(CalendarPatch patch) {
        remote = patch == null ? CalendarPatch.EMPTY : patch;
    }

    private MarketHours() {}

    public static boolean isOpen(MarketType market) {
        return isOpen(market, ZonedDateTime.now(zoneFor(market)));
    }

    /** now 须为对应市场时区的时间（黄金按北京时间判断） */
    static boolean isOpen(MarketType market, ZonedDateTime now) {
        return switch (market) {
            case A -> isAShareOpen(now);
            case HK -> isHKOpen(now);
            case US -> isUSOpen(now);
            case GOLD -> isGoldOpen(now);
        };
    }

    /** 异动判定用：标的所在市场当日是否处于交易时段（含午间休市，不含盘前/盘后与收盘后） */
    public static boolean isTradingSession(MarketType market) {
        return isTradingSession(market, ZonedDateTime.now(zoneFor(market)));
    }

    static boolean isTradingSession(MarketType market, ZonedDateTime now) {
        return switch (market) {
            case A -> isAShareSession(now);
            case HK -> isHKSession(now);
            case US -> isUSOpen(now);
            case GOLD -> isGoldOpen(now);
        };
    }

    static boolean isHoliday(MarketType market, LocalDate date) {
        CalendarPatch p = remote;
        return switch (market) {
            case A -> A_SHARE_HOLIDAYS.contains(date) || p.aHolidays.contains(date);
            case HK -> HK_HOLIDAYS.contains(date) || p.hkHolidays.contains(date);
            case US -> usRuleYear(date.getYear()).holidays().contains(date);
            case GOLD -> isGoldHoliday(date);
        };
    }

    static boolean isHKHalfDay(LocalDate date) {
        return HK_HALF_DAYS.contains(date) || remote.hkHalfDays.contains(date);
    }

    private static boolean usEarlyClose(LocalDate date) {
        return usRuleYear(date.getYear()).earlyCloses().contains(date);
    }

    /** 美元计价现货金共同休市日：元旦、圣诞（其他提前休市因平台而异未建模） */
    private static boolean isGoldHoliday(LocalDate date) {
        return (date.getMonthValue() == 1 && date.getDayOfMonth() == 1)
                || (date.getMonthValue() == 12 && date.getDayOfMonth() == 25);
    }

    private record UsRuleYear(Set<LocalDate> holidays, Set<LocalDate> earlyCloses) {}

    private static final Map<Integer, UsRuleYear> US_RULE_CACHE = new ConcurrentHashMap<>();

    /** 按 NYSE/Nasdaq 规则逐年推算美股休市日与提前收盘日（不依赖年度硬编码）
     *  休市：元旦（周六不补休）/ 马丁·路德·金 / 华盛顿诞辰 / 耶稣受难日 / 阵亡将士纪念日 /
     *  六月节 / 独立日 / 劳动节 / 感恩节 / 圣诞，周六节日提前至周五、周日节日顺延至周一。
     *  提前收盘：感恩节次日、7 月 3 日、平安夜（仅工作日且非休市日，常规 13:00、延长时段 17:00 收市）。 */
    private static UsRuleYear usRuleYear(int year) {
        return US_RULE_CACHE.computeIfAbsent(year, MarketHours::buildUsRuleYear);
    }

    private static UsRuleYear buildUsRuleYear(int year) {
        Set<LocalDate> holidays = new HashSet<>();
        addIfNotNull(holidays, observed(LocalDate.of(year, 1, 1), false));
        holidays.add(nthWeekday(year, 1, DayOfWeek.MONDAY, 3));
        holidays.add(nthWeekday(year, 2, DayOfWeek.MONDAY, 3));
        holidays.add(easterSunday(year).minusDays(2)); // 耶稣受难日
        holidays.add(lastWeekday(year, 5, DayOfWeek.MONDAY));
        addIfNotNull(holidays, observed(LocalDate.of(year, 6, 19), true));
        addIfNotNull(holidays, observed(LocalDate.of(year, 7, 4), true));
        holidays.add(nthWeekday(year, 9, DayOfWeek.MONDAY, 1));
        LocalDate thanksgiving = nthWeekday(year, 11, DayOfWeek.THURSDAY, 4);
        holidays.add(thanksgiving);
        addIfNotNull(holidays, observed(LocalDate.of(year, 12, 25), true));

        Set<LocalDate> earlyCloses = new HashSet<>();
        LocalDate afterThanksgiving = thanksgiving.plusDays(1);
        if (isWeekday(afterThanksgiving) && !holidays.contains(afterThanksgiving)) {
            earlyCloses.add(afterThanksgiving);
        }
        for (LocalDate candidate : new LocalDate[] {LocalDate.of(year, 7, 3), LocalDate.of(year, 12, 24)}) {
            if (isWeekday(candidate) && !holidays.contains(candidate)) {
                earlyCloses.add(candidate);
            }
        }
        return new UsRuleYear(Set.copyOf(holidays), Set.copyOf(earlyCloses));
    }

    private static void addIfNotNull(Set<LocalDate> set, LocalDate date) {
        if (date != null) set.add(date);
    }

    /** 周六节日：observeSaturday=true 提前至周五，false（元旦）不补休；周日节日顺延至周一 */
    private static LocalDate observed(LocalDate holiday, boolean observeSaturday) {
        DayOfWeek dow = holiday.getDayOfWeek();
        if (dow == DayOfWeek.SATURDAY) return observeSaturday ? holiday.minusDays(1) : null;
        if (dow == DayOfWeek.SUNDAY) return holiday.plusDays(1);
        return holiday;
    }

    private static LocalDate nthWeekday(int year, int month, DayOfWeek dow, int n) {
        LocalDate first = LocalDate.of(year, month, 1);
        int offset = (dow.getValue() - first.getDayOfWeek().getValue() + 7) % 7;
        return first.plusDays(offset + 7L * (n - 1));
    }

    private static LocalDate lastWeekday(int year, int month, DayOfWeek dow) {
        LocalDate last = YearMonth.of(year, month).atEndOfMonth();
        int offset = (last.getDayOfWeek().getValue() - dow.getValue() + 7) % 7;
        return last.minusDays(offset);
    }

    /** 匿名格里高利算法（Meeus/Jones/Butcher）求复活节周日，用于推算耶稣受难日 */
    private static LocalDate easterSunday(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31;
        int day = ((h + l - 7 * m + 114) % 31) + 1;
        return LocalDate.of(year, month, day);
    }

    private static boolean isWeekend(LocalDate date) {
        DayOfWeek dow = date.getDayOfWeek();
        return dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY;
    }

    private static boolean isWeekday(LocalDate date) {
        return !isWeekend(date);
    }

    private static ZoneId zoneFor(MarketType market) {
        return switch (market) {
            case A, GOLD -> SH_ZONE;
            case HK -> HK_ZONE;
            case US -> US_ZONE;
        };
    }

    /** A 股交易日 9:30-15:00（含 11:30-13:00 午间休市） */
    private static boolean isAShareSession(ZonedDateTime sh) {
        LocalDate date = sh.toLocalDate();
        if (isWeekend(date) || isHoliday(MarketType.A, date)) return false;
        LocalTime now = sh.toLocalTime();
        return !now.isBefore(LocalTime.of(9, 30)) && now.isBefore(LocalTime.of(15, 0));
    }

    /** 港股交易日 9:30-16:00（含 12:00-13:00 午间休市；半日市 12:00 收市） */
    private static boolean isHKSession(ZonedDateTime hk) {
        LocalDate date = hk.toLocalDate();
        if (isWeekend(date) || isHoliday(MarketType.HK, date)) return false;
        LocalTime now = hk.toLocalTime();
        LocalTime close = isHKHalfDay(date) ? LocalTime.of(12, 0) : LocalTime.of(16, 0);
        return !now.isBefore(LocalTime.of(9, 30)) && now.isBefore(close);
    }

    public static boolean isAShareOpen() {
        return isAShareOpen(ZonedDateTime.now(SH_ZONE));
    }

    private static boolean isAShareOpen(ZonedDateTime sh) {
        LocalDate date = sh.toLocalDate();
        if (isWeekend(date) || isHoliday(MarketType.A, date)) return false;
        LocalTime now = sh.toLocalTime();
        boolean morning = !now.isBefore(LocalTime.of(9, 30)) && now.isBefore(LocalTime.of(11, 30));
        boolean afternoon = !now.isBefore(LocalTime.of(13, 0)) && now.isBefore(LocalTime.of(15, 0));
        return morning || afternoon;
    }

    public static boolean isHKOpen() {
        return isHKOpen(ZonedDateTime.now(HK_ZONE));
    }

    private static boolean isHKOpen(ZonedDateTime hk) {
        LocalDate date = hk.toLocalDate();
        if (isWeekend(date) || isHoliday(MarketType.HK, date)) return false;
        LocalTime now = hk.toLocalTime();
        boolean morning = !now.isBefore(LocalTime.of(9, 30)) && now.isBefore(LocalTime.of(12, 0));
        boolean afternoon = !isHKHalfDay(date)
                && !now.isBefore(LocalTime.of(13, 0)) && now.isBefore(LocalTime.of(16, 0));
        return morning || afternoon;
    }

    /** 美股展示口径：仅隔夜与常规时段视为开市（隔夜实时价由新浪隔夜字段提供）；
     *  盘前 / 盘后延长时段未接入行情，按收盘处理（低频轮询、不计异动）。 */
    public static boolean isUSOpen() {
        return isUSOpen(ZonedDateTime.now(US_ZONE));
    }

    private static boolean isUSOpen(ZonedDateTime et) {
        String session = usSession(et);
        return US_SESSION_OVERNIGHT.equals(session) || US_SESSION_REGULAR.equals(session);
    }

    /** 美股所处时段（入参须为美东时间）：隔夜 / 盘前 / 盘中 / 盘后 视为开市，
     *  其余返回休市 / 节假日休市 / 周末休市。隔夜时段 21:00-24:00 归属次日交易日。
     *  提前收盘日常规 13:00 收市、盘后顺延至 17:00 收市。 */
    public static String usSession(ZonedDateTime et) {
        DayOfWeek dow = et.getDayOfWeek();
        int m = et.getHour() * 60 + et.getMinute();
        LocalDate date = et.toLocalDate();
        if (dow == DayOfWeek.SATURDAY) return US_SESSION_WEEKEND;
        if (dow == DayOfWeek.SUNDAY) {
            if (m < US_NIGHT_OPEN) return US_SESSION_WEEKEND;
            return isHoliday(MarketType.US, date.plusDays(1)) ? US_SESSION_HOLIDAY : US_SESSION_OVERNIGHT;
        }
        if (m >= US_NIGHT_OPEN) {
            if (dow == DayOfWeek.FRIDAY) return US_SESSION_WEEKEND;
            return isHoliday(MarketType.US, date.plusDays(1)) ? US_SESSION_HOLIDAY : US_SESSION_OVERNIGHT;
        }
        if (m < US_EXT_OPEN) {
            // 00:00-04:00 属隔夜时段（含 03:55 撤单到 04:00 重开的收尾，交易日未变）
            return isHoliday(MarketType.US, date) ? US_SESSION_HOLIDAY : US_SESSION_OVERNIGHT;
        }
        if (isHoliday(MarketType.US, date)) return US_SESSION_HOLIDAY; // 节假日白天全程休市
        if (m < US_REGULAR_OPEN) return US_SESSION_PRE_MARKET;
        boolean earlyClose = usEarlyClose(date);
        if (m < (earlyClose ? US_EARLY_REGULAR_CLOSE : US_REGULAR_CLOSE)) return US_SESSION_REGULAR;
        if (m < (earlyClose ? US_EARLY_EXT_CLOSE : US_EXT_CLOSE)) return US_SESSION_AFTER_HOURS;
        return US_SESSION_PAUSE;                                   // 20:00-21:00 每日休市（提前收盘日 17:00-21:00）
    }

    public static boolean isGoldOpen() {
        return isGoldOpen(ZonedDateTime.now(SH_ZONE));
    }

    /** 黄金按北京时间的交易时段：周一开市至周六收市为连续盘，每日结算休市窗
     *  （夏令时 05:00-06:00 / 冬令时 06:00-07:00）；早盘延续上一交易日，节假日按交易日归属判断。 */
    private static boolean isGoldOpen(ZonedDateTime sh) {
        LocalDate date = sh.toLocalDate();
        DayOfWeek dow = date.getDayOfWeek();
        LocalTime t = sh.toLocalTime();
        boolean dst = LONDON_ZONE.getRules().isDaylightSavings(sh.toInstant());
        LocalTime open = dst ? LocalTime.of(6, 0) : LocalTime.of(7, 0);
        LocalTime close = dst ? LocalTime.of(5, 0) : LocalTime.of(6, 0);
        return goldSessionOpen(date, dow, t, open, close);
    }

    /** 结算/节假日休市判断共用：确定当前时刻归属的交易日，再判该交易日是否休市 */
    private static boolean goldSessionOpen(LocalDate date, DayOfWeek dow, LocalTime t,
                                           LocalTime open, LocalTime close) {
        if (dow == DayOfWeek.SUNDAY) return false;
        LocalDate sessionDate;
        if (t.isBefore(close)) {
            // 早盘延续上一交易日：周一凌晨属周日休市，周六凌晨属周五交易日
            if (dow == DayOfWeek.MONDAY) return false;
            sessionDate = date.minusDays(1);
        } else {
            if (dow == DayOfWeek.SATURDAY || t.isBefore(open)) return false; // 结算休市窗
            sessionDate = date;
        }
        return !isHoliday(MarketType.GOLD, sessionDate);
    }

    /** 闭市原因文案（仅 isOpen 为 false 时调用）：区分午间休市 / 结算休市 / 节假日休市 / 周末休市等 */
    public static String closedReason(MarketType market) {
        return closedReason(market, ZonedDateTime.now(zoneFor(market)));
    }

    static String closedReason(MarketType market, ZonedDateTime now) {
        switch (market) {
            case A: {
                LocalDate date = now.toLocalDate();
                if (isWeekend(date)) return "周末休市";
                if (isHoliday(MarketType.A, date)) return "节假日休市";
                LocalTime t = now.toLocalTime();
                return !t.isBefore(LocalTime.of(11, 30)) && t.isBefore(LocalTime.of(13, 0)) ? "午间休市" : "闭市中";
            }
            case HK: {
                LocalDate date = now.toLocalDate();
                if (isWeekend(date)) return "周末休市";
                if (isHoliday(MarketType.HK, date)) return "节假日休市";
                LocalTime t = now.toLocalTime();
                return !t.isBefore(LocalTime.of(12, 0)) && t.isBefore(LocalTime.of(13, 0)) ? "午间休市" : "闭市中";
            }
            case US: {
                String s = usSession(now);
                if (US_SESSION_WEEKEND.equals(s)) return "周末休市";
                if (US_SESSION_HOLIDAY.equals(s)) return "节假日休市";
                if (US_SESSION_PRE_MARKET.equals(s)) return "盘前暂停";
                if (US_SESSION_AFTER_HOURS.equals(s)) return "盘后暂停";
                if (US_SESSION_PAUSE.equals(s)) return "休市";
                return "闭市中";
            }
            default: {
                LocalDate date = now.toLocalDate();
                DayOfWeek dow = date.getDayOfWeek();
                LocalTime t = now.toLocalTime();
                boolean dst = LONDON_ZONE.getRules().isDaylightSavings(now.toInstant());
                LocalTime open = dst ? LocalTime.of(6, 0) : LocalTime.of(7, 0);
                LocalTime close = dst ? LocalTime.of(5, 0) : LocalTime.of(6, 0);
                if (dow == DayOfWeek.SUNDAY) return "周末休市";
                if (dow == DayOfWeek.SATURDAY && !t.isBefore(close)) return "周末休市";
                if (dow == DayOfWeek.MONDAY && t.isBefore(open)) return "周末休市";
                LocalDate sessionDate = t.isBefore(close) ? date.minusDays(1) : date;
                if (isHoliday(MarketType.GOLD, sessionDate)) return "节假日休市";
                return "结算休市";
            }
        }
    }
}
