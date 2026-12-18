package com.plugin.finance;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.intellij.ide.util.PropertiesComponent;
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.util.concurrency.AppExecutorUtil;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A 股/港股交易日历热更新：从国内可达的公开数据源拉取（A 股节假日走 timor.tech 节假日接口，
 * 港股公众假期走香港政府 1823 公开的 JSON 日历并推导半日市），缓存到应用级配置并应用到 MarketHours。
 * 新年度数据由接口自动带出，无需发版、也无需自建托管；美股按规则推算、黄金休市固定。
 * 拉取失败或离线时静默沿用内置日历。
 */
public final class MarketCalendarService {

    private static final String TIMOR_URL_FORMAT = "https://timor.tech/api/holiday/year/%d";
    private static final String HK_HOLIDAYS_URL = "https://www.1823.gov.hk/common/ical/en.json";
    private static final String CACHE_KEY = "finance.calendar.cache";
    private static final String FETCHED_AT_KEY = "finance.calendar.fetchedAt";
    private static final long REFRESH_INTERVAL_MS = TimeUnit.HOURS.toMillis(24);
    private static final long MIN_RETRY_MS = TimeUnit.HOURS.toMillis(1);
    private static final ZoneId SH_ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter IC_DATE = DateTimeFormatter.BASIC_ISO_DATE;
    private static final AtomicBoolean inFlight = new AtomicBoolean(false);
    private static volatile long lastAttemptAt = 0;

    public static MarketCalendarService getInstance() {
        return ApplicationManager.getApplication().getService(MarketCalendarService.class);
    }

    public MarketCalendarService() {
        loadCached();
    }

    /** 港股公众假期与推导出的半日市 */
    static final class HkCalendar {
        final Set<LocalDate> holidays;
        final Set<LocalDate> halfDays;

        HkCalendar(Set<LocalDate> holidays, Set<LocalDate> halfDays) {
            this.holidays = holidays;
            this.halfDays = halfDays;
        }
    }

    /** IDE 启动时调用：先应用本地缓存，超过 24 小时未刷新则后台拉取远程日历 */
    public void refreshIfStale() {
        long now = System.currentTimeMillis();
        long fetchedAt = parseLong(PropertiesComponent.getInstance().getValue(FETCHED_AT_KEY, "0"));
        if (now - fetchedAt < REFRESH_INTERVAL_MS) return;
        if (now - lastAttemptAt < MIN_RETRY_MS) return;
        lastAttemptAt = now;
        if (!inFlight.compareAndSet(false, true)) return;
        MarketHours.CalendarPatch cached = parseCache(PropertiesComponent.getInstance().getValue(CACHE_KEY, ""));
        AppExecutorUtil.getAppExecutorService().execute(() -> {
            try {
                refreshRemote(cached);
            } finally {
                inFlight.set(false);
            }
        });
    }

    private void refreshRemote(MarketHours.CalendarPatch cached) {
        int year = LocalDate.now(SH_ZONE).getYear();
        Set<LocalDate> aShare = fetchAShareHolidays(year, year + 1);
        HkCalendar hk = null;
        try {
            hk = parseHkCalendar(fetch(HK_HOLIDAYS_URL));
        } catch (Exception e) {
            PluginLog.info("[MarketCalendar] 港股日历拉取失败: " + e.getMessage());
        }
        boolean aOk = aShare != null && !aShare.isEmpty();
        boolean hkOk = hk != null && (!hk.holidays.isEmpty() || !hk.halfDays.isEmpty());
        if (!aOk && !hkOk) return;

        Set<LocalDate> aSet = union(aShare, cached.aHolidays);
        Set<LocalDate> hkSet = union(hk != null ? hk.holidays : null, cached.hkHolidays);
        Set<LocalDate> halfSet = union(hk != null ? hk.halfDays : null, cached.hkHalfDays);
        MarketHours.CalendarPatch patch = new MarketHours.CalendarPatch(aSet, hkSet, halfSet);
        MarketHours.applyRemoteCalendar(patch);
        String cacheJson = serializeCache(patch);
        ApplicationManager.getApplication().invokeLater(() -> {
            PropertiesComponent pc = PropertiesComponent.getInstance();
            pc.setValue(CACHE_KEY, cacheJson);
            pc.setValue(FETCHED_AT_KEY, String.valueOf(System.currentTimeMillis()));
        });
        PluginLog.info("[MarketCalendar] 交易日历已更新: A=" + aSet.size() + " HK=" + hkSet.size()
                + " halfDays=" + halfSet.size());
    }

    private void loadCached() {
        try {
            String raw = PropertiesComponent.getInstance().getValue(CACHE_KEY, "");
            if (raw == null || raw.isEmpty()) return;
            MarketHours.CalendarPatch patch = parseCache(raw);
            if (!patch.isEmpty()) {
                MarketHours.applyRemoteCalendar(patch);
            }
        } catch (Exception e) {
            PluginLog.info("[MarketCalendar] 读取缓存日历失败: " + e.getMessage());
        }
    }

    /** 逐源尝试拉取 A 股节假日（当前年与次年），全部失败返回 null */
    private static Set<LocalDate> fetchAShareHolidays(int... years) {
        Set<LocalDate> result = new HashSet<>();
        boolean anySuccess = false;
        for (int year : years) {
            try {
                Set<LocalDate> parsed = parseAShareHolidays(fetch(String.format(TIMOR_URL_FORMAT, year)));
                anySuccess = true;
                result.addAll(parsed);
            } catch (Exception e) {
                PluginLog.info("[MarketCalendar] A股日历拉取失败(" + year + "): " + e.getMessage());
            }
        }
        return anySuccess ? result : null;
    }

    private static Set<LocalDate> union(Set<LocalDate> fetched, Set<LocalDate> cached) {
        Set<LocalDate> result = new HashSet<>(cached);
        if (fetched != null) result.addAll(fetched);
        return result;
    }

    private static String fetch(String urlStr) throws Exception {
        URL url = URI.create(urlStr).toURL();
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("User-Agent", "Mozilla/5.0");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
            return sb.toString();
        } finally {
            conn.disconnect();
        }
    }

    private static long parseLong(String s) {
        try {
            return Long.parseLong(s);
        } catch (Exception e) {
            return 0;
        }
    }

    /** 解析 timor.tech 节假日接口：取 holiday=true 的工作日日期（周末调休上班日不计入休市） */
    static Set<LocalDate> parseAShareHolidays(String json) {
        Set<LocalDate> result = new HashSet<>();
        if (json == null || json.trim().isEmpty()) return result;
        try {
            JsonElement rootEl = JsonParser.parseString(json);
            if (!rootEl.isJsonObject()) return result;
            JsonObject root = rootEl.getAsJsonObject();
            JsonElement code = root.get("code");
            if (code != null && code.isJsonPrimitive() && code.getAsInt() != 0) return result;
            JsonElement holidayEl = root.get("holiday");
            if (holidayEl == null || !holidayEl.isJsonObject()) return result;
            for (Map.Entry<String, JsonElement> entry : holidayEl.getAsJsonObject().entrySet()) {
                if (!entry.getValue().isJsonObject()) continue;
                JsonObject item = entry.getValue().getAsJsonObject();
                JsonElement isHoliday = item.get("holiday");
                if (isHoliday == null || !isHoliday.isJsonPrimitive() || !isHoliday.getAsBoolean()) continue;
                LocalDate date = parseDate(item.has("date") ? item.get("date") : null, entry.getKey());
                if (date != null && isWeekday(date)) result.add(date);
            }
        } catch (Exception ignored) {
            // 非法响应按空结果处理，由上层回退缓存/内置日历
        }
        return result;
    }

    /** 解析香港政府 1823 公众假期 JSON（iCal JSON 结构）：返回假期日 + 推导半日市
     *  （农历除夕、平安夜、除夕，仅工作日且非假期日）；非法响应返回 null */
    static HkCalendar parseHkCalendar(String json) {
        if (json == null || json.trim().isEmpty()) return null;
        Set<LocalDate> holidays = new HashSet<>();
        List<LocalDate> lunarNewYearDays = new ArrayList<>();
        try {
            JsonElement rootEl = JsonParser.parseString(stripBom(json));
            if (!rootEl.isJsonObject()) return null;
            JsonElement cals = rootEl.getAsJsonObject().get("vcalendar");
            if (cals == null || !cals.isJsonArray()) return null;
            for (JsonElement calEl : cals.getAsJsonArray()) {
                if (!calEl.isJsonObject()) continue;
                JsonElement events = calEl.getAsJsonObject().get("vevent");
                if (events == null || !events.isJsonArray()) continue;
                for (JsonElement eventEl : events.getAsJsonArray()) {
                    if (!eventEl.isJsonObject()) continue;
                    JsonObject event = eventEl.getAsJsonObject();
                    LocalDate date = parseIcStart(event.get("dtstart"));
                    if (date == null) continue;
                    holidays.add(date);
                    JsonElement summaryEl = event.get("summary");
                    String summary = summaryEl != null && summaryEl.isJsonPrimitive()
                            ? summaryEl.getAsString().toLowerCase(Locale.ROOT).replace('’', '\'')
                            : "";
                    int lnyDay = lunarNewYearDay(summary);
                    if (lnyDay > 0) {
                        lunarNewYearDays.add(date.minusDays(lnyDay - 1));
                    }
                }
            }
        } catch (Exception e) {
            return null;
        }
        if (holidays.isEmpty()) return null;

        Set<LocalDate> halfDays = new HashSet<>();
        for (LocalDate lunarNewYearDay1 : lunarNewYearDays) {
            LocalDate eve = lunarNewYearDay1.minusDays(1);
            if (isWeekday(eve) && !holidays.contains(eve)) halfDays.add(eve);
        }
        Set<Integer> years = new HashSet<>();
        for (LocalDate date : holidays) years.add(date.getYear());
        for (int year : years) {
            for (LocalDate candidate : new LocalDate[] {LocalDate.of(year, 12, 24), LocalDate.of(year, 12, 31)}) {
                if (isWeekday(candidate) && !holidays.contains(candidate)) halfDays.add(candidate);
            }
        }
        return new HkCalendar(holidays, halfDays);
    }

    /** 摘要为农历新年第几天：Lunar New Year's Day → 1，The second/third/fourth day → 2/3/4，其余返回 0 */
    private static int lunarNewYearDay(String summary) {
        if (!summary.contains("lunar new year")) return 0;
        if (summary.contains("second day")) return 2;
        if (summary.contains("third day")) return 3;
        if (summary.contains("fourth day")) return 4;
        return 1;
    }

    private static LocalDate parseIcStart(JsonElement dtstart) {
        if (dtstart == null || !dtstart.isJsonArray()) return null;
        JsonArray arr = dtstart.getAsJsonArray();
        if (arr.isEmpty() || !arr.get(0).isJsonPrimitive()) return null;
        return parseDate(arr.get(0), null);
    }

    private static LocalDate parseDate(JsonElement element, String fallback) {
        String raw = null;
        if (element != null && element.isJsonPrimitive()) {
            raw = element.getAsString().trim();
        } else if (fallback != null) {
            raw = fallback.trim();
        }
        if (raw == null || raw.isEmpty()) return null;
        try {
            if (raw.length() == 8 && raw.chars().allMatch(Character::isDigit)) {
                return LocalDate.parse(raw, IC_DATE);
            }
            return LocalDate.parse(raw);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isWeekday(LocalDate date) {
        DayOfWeek dow = date.getDayOfWeek();
        return dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY;
    }

    private static String stripBom(String s) {
        return !s.isEmpty() && s.charAt(0) == '\uFEFF' ? s.substring(1) : s;
    }

    static String serializeCache(MarketHours.CalendarPatch patch) {
        JsonObject root = new JsonObject();
        root.add("a", toJsonArray(patch.aHolidays));
        root.add("hk", toJsonArray(patch.hkHolidays));
        root.add("hkHalfDays", toJsonArray(patch.hkHalfDays));
        return root.toString();
    }

    static MarketHours.CalendarPatch parseCache(String json) {
        if (json == null || json.trim().isEmpty()) return MarketHours.CalendarPatch.EMPTY;
        try {
            JsonElement rootEl = JsonParser.parseString(json);
            if (!rootEl.isJsonObject()) return MarketHours.CalendarPatch.EMPTY;
            JsonObject root = rootEl.getAsJsonObject();
            return new MarketHours.CalendarPatch(
                    dateArray(root, "a"),
                    dateArray(root, "hk"),
                    dateArray(root, "hkHalfDays"));
        } catch (Exception e) {
            return MarketHours.CalendarPatch.EMPTY;
        }
    }

    private static JsonArray toJsonArray(Set<LocalDate> dates) {
        JsonArray arr = new JsonArray();
        dates.stream().sorted().forEach(d -> arr.add(d.toString()));
        return arr;
    }

    private static Set<LocalDate> dateArray(JsonObject root, String key) {
        Set<LocalDate> result = new HashSet<>();
        JsonElement el = root.get(key);
        if (el == null || !el.isJsonArray()) return result;
        for (JsonElement item : el.getAsJsonArray()) {
            LocalDate date = parseDate(item, null);
            if (date != null) result.add(date);
        }
        return result;
    }
}
