package com.plugin.finance;

import org.junit.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MarketHoursTest {

    private static final ZoneId SH = ZoneId.of("Asia/Shanghai");
    private static final ZoneId HK = ZoneId.of("Asia/Hong_Kong");
    private static final ZoneId US = MarketHours.US_ZONE;

    private static ZonedDateTime at(ZoneId zone, int y, int mo, int d, int h, int mi) {
        return ZonedDateTime.of(y, mo, d, h, mi, 0, 0, zone);
    }

    // ---------- A 股 ----------

    @Test
    public void aShareHolidaysClosed() {
        ZonedDateTime springFestival = at(SH, 2026, 2, 16, 10, 0);
        assertFalse(MarketHours.isOpen(MarketType.A, springFestival));
        assertEquals("节假日休市", MarketHours.closedReason(MarketType.A, springFestival));
        assertFalse(MarketHours.isTradingSession(MarketType.A, springFestival));

        assertFalse(MarketHours.isOpen(MarketType.A, at(SH, 2026, 10, 1, 10, 0)));
        assertFalse(MarketHours.isOpen(MarketType.A, at(SH, 2027, 2, 5, 10, 0)));   // 2027 除夕
    }

    @Test
    public void aShareTradingAndBreaks() {
        assertTrue(MarketHours.isOpen(MarketType.A, at(SH, 2026, 1, 5, 10, 0)));    // 元旦后首日
        assertTrue(MarketHours.isOpen(MarketType.A, at(SH, 2027, 2, 15, 10, 0)));   // 2027 春节后首日

        ZonedDateTime lunch = at(SH, 2026, 2, 24, 12, 0);
        assertFalse(MarketHours.isOpen(MarketType.A, lunch));
        assertEquals("午间休市", MarketHours.closedReason(MarketType.A, lunch));
        assertTrue(MarketHours.isTradingSession(MarketType.A, lunch));              // 异动判定含午间休市

        assertFalse(MarketHours.isOpen(MarketType.A, at(SH, 2026, 2, 24, 15, 0)));
        assertFalse(MarketHours.isTradingSession(MarketType.A, at(SH, 2026, 2, 24, 15, 0)));
    }

    @Test
    public void aShareWeekendAlwaysClosed() {
        // 2026-02-28 为春节调休上班日（周六），交易所仍休市
        ZonedDateTime workdayWeekend = at(SH, 2026, 2, 28, 10, 0);
        assertFalse(MarketHours.isOpen(MarketType.A, workdayWeekend));
        assertEquals("周末休市", MarketHours.closedReason(MarketType.A, workdayWeekend));
    }

    // ---------- 港股 ----------

    @Test
    public void hkHolidaysAndHalfDays() {
        ZonedDateTime lunarNewYear = at(HK, 2026, 2, 17, 10, 0);
        assertFalse(MarketHours.isOpen(MarketType.HK, lunarNewYear));
        assertEquals("节假日休市", MarketHours.closedReason(MarketType.HK, lunarNewYear));

        // 农历除夕半日市：仅上午开市
        ZonedDateTime halfMorning = at(HK, 2026, 2, 16, 10, 0);
        assertTrue(MarketHours.isOpen(MarketType.HK, halfMorning));
        assertTrue(MarketHours.isTradingSession(MarketType.HK, halfMorning));
        assertFalse(MarketHours.isOpen(MarketType.HK, at(HK, 2026, 2, 16, 14, 30)));
        assertFalse(MarketHours.isTradingSession(MarketType.HK, at(HK, 2026, 2, 16, 14, 30)));
        assertFalse(MarketHours.isOpen(MarketType.HK, at(HK, 2026, 12, 31, 14, 0)));

        // 正常交易日午间休市与下午盘
        ZonedDateTime lunch = at(HK, 2026, 3, 2, 12, 30);
        assertFalse(MarketHours.isOpen(MarketType.HK, lunch));
        assertEquals("午间休市", MarketHours.closedReason(MarketType.HK, lunch));
        assertTrue(MarketHours.isOpen(MarketType.HK, at(HK, 2026, 3, 2, 14, 30)));

        // 2027 日历
        assertFalse(MarketHours.isOpen(MarketType.HK, at(HK, 2027, 4, 5, 10, 0)));   // 清明
        assertFalse(MarketHours.isOpen(MarketType.HK, at(HK, 2027, 12, 27, 10, 0))); // 圣诞节后首个周日
        assertTrue(MarketHours.isOpen(MarketType.HK, at(HK, 2027, 3, 2, 14, 30)));
    }

    // ---------- 美股 ----------

    @Test
    public void usEarlyCloseSessionBoundaries() {
        assertEquals(MarketHours.US_SESSION_PRE_MARKET, MarketHours.usSession(at(US, 2026, 11, 27, 9, 29)));
        assertEquals(MarketHours.US_SESSION_REGULAR, MarketHours.usSession(at(US, 2026, 11, 27, 12, 59)));
        assertEquals(MarketHours.US_SESSION_AFTER_HOURS, MarketHours.usSession(at(US, 2026, 11, 27, 13, 0)));
        assertEquals(MarketHours.US_SESSION_AFTER_HOURS, MarketHours.usSession(at(US, 2026, 11, 27, 16, 59)));
        assertEquals(MarketHours.US_SESSION_PAUSE, MarketHours.usSession(at(US, 2026, 11, 27, 17, 0)));

        ZonedDateTime earlyAfternoon = at(US, 2026, 11, 27, 14, 0);
        assertFalse(MarketHours.isOpen(MarketType.US, earlyAfternoon));
        assertEquals("盘后暂停", MarketHours.closedReason(MarketType.US, earlyAfternoon));

        // 平安夜 2026 与 2027 感恩节次日
        assertEquals(MarketHours.US_SESSION_AFTER_HOURS, MarketHours.usSession(at(US, 2026, 12, 24, 13, 30)));
        assertEquals(MarketHours.US_SESSION_AFTER_HOURS, MarketHours.usSession(at(US, 2027, 11, 26, 13, 30)));
    }

    @Test
    public void usNormalDayAndHolidays() {
        assertEquals(MarketHours.US_SESSION_HOLIDAY, MarketHours.usSession(at(US, 2026, 4, 3, 10, 0)));
        assertFalse(MarketHours.isOpen(MarketType.US, at(US, 2026, 4, 3, 10, 0)));
        assertEquals("节假日休市", MarketHours.closedReason(MarketType.US, at(US, 2026, 4, 3, 10, 0)));

        ZonedDateTime normal = at(US, 2026, 11, 30, 15, 59);
        assertEquals(MarketHours.US_SESSION_REGULAR, MarketHours.usSession(normal));
        assertTrue(MarketHours.isOpen(MarketType.US, normal));
        assertEquals(MarketHours.US_SESSION_AFTER_HOURS, MarketHours.usSession(at(US, 2026, 11, 30, 16, 0)));
        assertEquals(MarketHours.US_SESSION_PAUSE, MarketHours.usSession(at(US, 2026, 11, 30, 20, 0)));

        // 节假日落在周一：周日晚 21:00 不开隔夜
        assertEquals(MarketHours.US_SESSION_HOLIDAY, MarketHours.usSession(at(US, 2026, 1, 18, 21, 0)));
        assertEquals(MarketHours.US_SESSION_WEEKEND, MarketHours.usSession(at(US, 2026, 1, 18, 20, 59)));
        // 普通周日晚开隔夜；周五晚不开
        assertTrue(MarketHours.isOpen(MarketType.US, at(US, 2026, 1, 11, 21, 0)));
        assertEquals(MarketHours.US_SESSION_WEEKEND, MarketHours.usSession(at(US, 2026, 1, 9, 21, 0)));
    }

    // ---------- 黄金 ----------

    @Test
    public void goldChristmasAndNewYear() {
        ZonedDateTime christmasDay = at(SH, 2026, 12, 25, 10, 0);
        assertFalse(MarketHours.isOpen(MarketType.GOLD, christmasDay));
        assertEquals("节假日休市", MarketHours.closedReason(MarketType.GOLD, christmasDay));

        // 周五凌晨仍延续周四交易日（冬令时 06:00 收市）
        assertTrue(MarketHours.isOpen(MarketType.GOLD, at(SH, 2026, 12, 25, 4, 0)));
        // 周六凌晨延续周五（节假日）交易日
        ZonedDateTime satAfterHoliday = at(SH, 2026, 12, 26, 3, 0);
        assertFalse(MarketHours.isOpen(MarketType.GOLD, satAfterHoliday));
        assertEquals("节假日休市", MarketHours.closedReason(MarketType.GOLD, satAfterHoliday));
        assertEquals("周末休市", MarketHours.closedReason(MarketType.GOLD, at(SH, 2026, 12, 26, 8, 0)));

        // 圣诞平安夜等
        assertFalse(MarketHours.isOpen(MarketType.GOLD, at(SH, 2027, 1, 1, 10, 0)));
        assertTrue(MarketHours.isOpen(MarketType.GOLD, at(SH, 2026, 12, 24, 10, 0)));
    }

    @Test
    public void usRuleCalendarBeyondHardcodedYears() {
        // 2028：MLK 1/17、独立日 7/4（周二）前一日 7/3 提前收盘、感恩节 11/23 次日 11/24 提前收盘、圣诞 12/25
        assertEquals(MarketHours.US_SESSION_HOLIDAY, MarketHours.usSession(at(US, 2028, 1, 17, 10, 0)));
        assertEquals(MarketHours.US_SESSION_REGULAR, MarketHours.usSession(at(US, 2028, 7, 3, 12, 30)));
        assertEquals(MarketHours.US_SESSION_AFTER_HOURS, MarketHours.usSession(at(US, 2028, 7, 3, 13, 30)));
        assertEquals(MarketHours.US_SESSION_AFTER_HOURS, MarketHours.usSession(at(US, 2028, 11, 24, 13, 30)));
        assertEquals(MarketHours.US_SESSION_HOLIDAY, MarketHours.usSession(at(US, 2028, 12, 25, 10, 0)));
        // 2029 耶稣受难日 3/30（复活节 4/1）
        assertEquals(MarketHours.US_SESSION_HOLIDAY, MarketHours.usSession(at(US, 2029, 3, 30, 10, 0)));
        // 2027 独立日（周日）顺延周一 7/5 休市，7/2 不提前收盘
        assertEquals(MarketHours.US_SESSION_HOLIDAY, MarketHours.usSession(at(US, 2027, 7, 5, 10, 0)));
        assertEquals(MarketHours.US_SESSION_REGULAR, MarketHours.usSession(at(US, 2027, 7, 2, 12, 30)));
    }

    @Test
    public void goldFixedHolidaysBeyondHardcodedYears() {
        ZonedDateTime christmas2028 = at(SH, 2028, 12, 25, 10, 0);
        assertFalse(MarketHours.isOpen(MarketType.GOLD, christmas2028));
        assertEquals("节假日休市", MarketHours.closedReason(MarketType.GOLD, christmas2028));
        assertFalse(MarketHours.isOpen(MarketType.GOLD, at(SH, 2028, 1, 1, 10, 0)));
        assertTrue(MarketHours.isOpen(MarketType.GOLD, at(SH, 2028, 12, 22, 10, 0)));
    }

    @Test
    public void goldDstAndSettlementWindow() {
        // 伦敦夏令时：周一 06:00 开市（北京时间），冬令时 07:00
        assertTrue(MarketHours.isOpen(MarketType.GOLD, at(SH, 2026, 7, 6, 6, 0)));
        assertFalse(MarketHours.isOpen(MarketType.GOLD, at(SH, 2026, 7, 6, 5, 30)));
        assertFalse(MarketHours.isOpen(MarketType.GOLD, at(SH, 2026, 12, 7, 6, 30)));
        assertTrue(MarketHours.isOpen(MarketType.GOLD, at(SH, 2026, 12, 7, 7, 0)));

        // 夏令时每日 05:00-06:00 结算休市
        ZonedDateTime settlement = at(SH, 2026, 7, 7, 5, 30);
        assertFalse(MarketHours.isOpen(MarketType.GOLD, settlement));
        assertEquals("结算休市", MarketHours.closedReason(MarketType.GOLD, settlement));
        assertTrue(MarketHours.isOpen(MarketType.GOLD, at(SH, 2026, 7, 7, 4, 30)));
        assertTrue(MarketHours.isOpen(MarketType.GOLD, at(SH, 2026, 7, 7, 6, 0)));
    }
}
