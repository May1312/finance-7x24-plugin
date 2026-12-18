package com.plugin.finance;

import org.junit.After;
import org.junit.Test;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MarketCalendarServiceTest {

    private static final ZoneId SH = ZoneId.of("Asia/Shanghai");
    private static final ZoneId HK = ZoneId.of("Asia/Hong_Kong");

    @After
    public void resetRemote() {
        MarketHours.applyRemoteCalendar(null);
    }

    @Test
    public void parseAShareHolidaysFiltersWeekendsAndNonHolidays() {
        String json = "{\"code\":0,\"holiday\":{"
                + "\"01-01\":{\"holiday\":true,\"name\":\"元旦\",\"date\":\"2028-01-01\"},"
                + "\"01-03\":{\"holiday\":true,\"name\":\"元旦\",\"date\":\"2028-01-03\"},"
                + "\"01-31\":{\"holiday\":false,\"name\":\"春节前补班\",\"date\":\"2028-01-31\"},"
                + "\"bad\":{\"holiday\":true,\"date\":\"not-a-date\"}}}";
        Set<LocalDate> result = MarketCalendarService.parseAShareHolidays(json);
        assertEquals(Set.of(LocalDate.of(2028, 1, 3)), result);

        assertTrue(MarketCalendarService.parseAShareHolidays("{\"code\":-1}").isEmpty());
        assertTrue(MarketCalendarService.parseAShareHolidays("not json").isEmpty());
    }

    @Test
    public void parseHkCalendarDerivesHalfDays() {
        String json = "{\"vcalendar\":[{\"vevent\":["
                + "{\"dtstart\":[\"20270206\",{\"value\":\"DATE\"}],\"summary\":\"Lunar New Year's Day\"},"
                + "{\"dtstart\":[\"20270208\",{\"value\":\"DATE\"}],\"summary\":\"The third day of Lunar New Year\"},"
                + "{\"dtstart\":[\"20271225\",{\"value\":\"DATE\"}],\"summary\":\"Christmas Day\"},"
                + "{\"dtstart\":[\"20260217\",{\"value\":\"DATE\"}],\"summary\":\"Lunar New Year’s Day\"}"
                + "]}]}";
        MarketCalendarService.HkCalendar hk = MarketCalendarService.parseHkCalendar(json);
        assertNotNull(hk);
        assertTrue(hk.holidays.contains(LocalDate.of(2027, 2, 6)));
        assertTrue(hk.holidays.contains(LocalDate.of(2026, 2, 17)));
        assertEquals(Set.of(
                LocalDate.of(2026, 2, 16),
                LocalDate.of(2026, 12, 24),
                LocalDate.of(2026, 12, 31),
                LocalDate.of(2027, 2, 5),
                LocalDate.of(2027, 12, 24),
                LocalDate.of(2027, 12, 31)), hk.halfDays);
        assertNull(MarketCalendarService.parseHkCalendar("not json"));
        assertNull(MarketCalendarService.parseHkCalendar("{}"));
    }

    @Test
    public void cacheRoundTripAndApplyPatch() {
        MarketHours.CalendarPatch patch = new MarketHours.CalendarPatch(
                Set.of(LocalDate.of(2028, 1, 3)),
                Set.of(LocalDate.of(2028, 1, 4)),
                Set.of(LocalDate.of(2028, 2, 3)));
        String json = MarketCalendarService.serializeCache(patch);
        MarketHours.CalendarPatch parsed = MarketCalendarService.parseCache(json);
        assertEquals(patch.aHolidays, parsed.aHolidays);
        assertEquals(patch.hkHolidays, parsed.hkHolidays);
        assertEquals(patch.hkHalfDays, parsed.hkHalfDays);
        assertTrue(MarketCalendarService.parseCache("not json").isEmpty());

        MarketHours.applyRemoteCalendar(parsed);
        assertFalse(MarketHours.isOpen(MarketType.A, ZonedDateTime.of(2028, 1, 3, 10, 0, 0, 0, SH)));
        assertEquals("节假日休市",
                MarketHours.closedReason(MarketType.A, ZonedDateTime.of(2028, 1, 3, 10, 0, 0, 0, SH)));
        assertFalse(MarketHours.isOpen(MarketType.HK, ZonedDateTime.of(2028, 1, 4, 10, 0, 0, 0, HK)));
        // 半日市 2028-02-03（周四）：上午开市、下午休市
        assertTrue(MarketHours.isOpen(MarketType.HK, ZonedDateTime.of(2028, 2, 3, 10, 0, 0, 0, HK)));
        assertFalse(MarketHours.isOpen(MarketType.HK, ZonedDateTime.of(2028, 2, 3, 14, 0, 0, 0, HK)));
    }
}
