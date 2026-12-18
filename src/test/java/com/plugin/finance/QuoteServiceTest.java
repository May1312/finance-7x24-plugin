package com.plugin.finance;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class QuoteServiceTest {

    private static String[] filledFields(int size) {
        String[] fields = new String[size];
        for (int i = 0; i < size; i++) {
            fields[i] = "";
        }
        return fields;
    }

    @Test
    public void parseRequestedCodeMapsMarketsAndSourceCodes() {
        QuoteService.RequestedCode a = QuoteService.parseRequestedCode("sh600000");
        assertNotNull(a);
        assertEquals("600000", a.code);
        assertEquals(MarketType.A, a.marketType);
        assertEquals(1, a.eastmoneyMarket);
        assertEquals("sh600000", a.tencentCode);
        assertEquals("sh600000", a.sinaCode);

        QuoteService.RequestedCode sz = QuoteService.parseRequestedCode("002594");
        assertNotNull(sz);
        assertEquals("sz002594", sz.tencentCode);
        assertEquals(0, sz.eastmoneyMarket);

        QuoteService.RequestedCode hk = QuoteService.parseRequestedCode("hk00700");
        assertNotNull(hk);
        assertEquals("00700", hk.code);
        assertEquals("00700", hk.displayCode);
        assertEquals(MarketType.HK, hk.marketType);
        assertEquals(116, hk.eastmoneyMarket);
        assertEquals("hk00700", hk.tencentCode);
        assertEquals("rt_hk00700", hk.sinaCode);

        QuoteService.RequestedCode us = QuoteService.parseRequestedCode("usAAPL");
        assertNotNull(us);
        assertEquals("aapl", us.code);
        assertEquals("AAPL", us.displayCode);
        assertEquals(MarketType.US, us.marketType);
        assertEquals("usAAPL", us.tencentCode);
        assertEquals("gb_aapl", us.sinaCode);

        QuoteService.RequestedCode gold = QuoteService.parseRequestedCode("xauusd");
        assertNotNull(gold);
        assertEquals("xau", gold.code);
        assertEquals(MarketType.GOLD, gold.marketType);
        assertEquals("hf_XAU", gold.tencentCode);

        assertNull(QuoteService.parseRequestedCode("abc"));
        assertNull(QuoteService.parseRequestedCode(""));
    }

    @Test
    public void extractVariableAndPayload() {
        assertEquals("sh600000", QuoteService.extractVariableCode("v_sh600000=\"abc\";", "v_"));
        assertEquals("gb_aapl", QuoteService.extractVariableCode("var hq_str_gb_aapl=\"x\";", "hq_str_"));
        assertEquals("", QuoteService.extractVariableCode("no equals sign", "v_"));
        assertEquals("", QuoteService.extractVariableCode("v_sh600000=\"abc\";", "hq_str_"));

        assertEquals("abc", QuoteService.extractPayload("v_sh600000=\"abc\";"));
        assertNull(QuoteService.extractPayload("no quotes"));
        assertNull(QuoteService.extractPayload("only\"one"));
    }

    @Test
    public void parseTencentNormalFields() {
        String[] fields = filledFields(35);
        fields[1] = "贵州茅台";
        fields[3] = "1500.0";
        fields[4] = "1490.0";
        fields[5] = "1495.0";
        fields[31] = "10.0";
        fields[32] = "0.67";
        fields[33] = "1510.0";
        fields[34] = "1488.0";

        QuoteItem item = QuoteService.parseTencentFields(fields, "600519");
        assertNotNull(item);
        assertEquals("600519", item.getCode());
        assertEquals("贵州茅台", item.getName());
        assertEquals(1500.0, item.getPrice(), 0.0001);
        assertEquals(0.67, item.getChangePercent(), 0.0001);
        assertEquals(10.0, item.getChangeAmount(), 0.0001);
        assertEquals(1495.0, item.getOpenPrice(), 0.0001);
        assertEquals(1490.0, item.getClosePrice(), 0.0001);
        assertEquals(1510.0, item.getHighPrice(), 0.0001);
        assertEquals(1488.0, item.getLowPrice(), 0.0001);

        assertNull(QuoteService.parseTencentFields(filledFields(32), "600519"));
        String[] emptyName = filledFields(35);
        emptyName[1] = "";
        assertNull(QuoteService.parseTencentFields(emptyName, "600519"));
    }

    @Test
    public void parseEastmoneyQuoteFields() {
        JsonObject quote = JsonParser.parseString("{\"f12\":\"600000\",\"f14\":\"浦发银行\","
                + "\"f2\":7.5,\"f3\":1.2,\"f4\":0.09,\"f17\":7.4,\"f18\":7.41,\"f15\":7.6,\"f16\":7.38}")
                .getAsJsonObject();
        QuoteService.RequestedCode rc = QuoteService.parseRequestedCode("sh600000");
        QuoteItem item = QuoteService.parseEastmoneyQuote(quote, rc);
        assertEquals("600000", item.getCode());
        assertEquals("浦发银行", item.getName());
        assertEquals(7.5, item.getPrice(), 0.0001);
        assertEquals(1.2, item.getChangePercent(), 0.0001);
        assertEquals(0.09, item.getChangeAmount(), 0.0001);
        assertEquals(7.4, item.getOpenPrice(), 0.0001);
        assertEquals(7.41, item.getClosePrice(), 0.0001);
        assertEquals(7.6, item.getHighPrice(), 0.0001);
        assertEquals(7.38, item.getLowPrice(), 0.0001);

        QuoteItem partial = QuoteService.parseEastmoneyQuote(new JsonObject(), rc);
        assertEquals(0.0, partial.getPrice(), 0.0001);
        assertEquals("", partial.getName());
    }

    @Test
    public void parseSinaAShareFields() {
        QuoteItem item = QuoteService.parseSinaA(
                new String[]{"浦发银行", "7.40", "7.41", "7.50", "7.52", "7.38"}, "600000");
        assertNotNull(item);
        assertEquals("600000", item.getCode());
        assertEquals("浦发银行", item.getName());
        assertEquals(7.50, item.getPrice(), 0.0001);
        assertEquals(7.41, item.getClosePrice(), 0.0001);
        assertEquals(0.09, item.getChangeAmount(), 0.0001);
        assertEquals(0.09 / 7.41 * 100, item.getChangePercent(), 0.0001);
        assertEquals(7.40, item.getOpenPrice(), 0.0001);
        assertEquals(7.52, item.getHighPrice(), 0.0001);
        assertEquals(7.38, item.getLowPrice(), 0.0001);

        assertNull(QuoteService.parseSinaA(new String[]{"", "1", "2", "3"}, "600000"));
    }

    @Test
    public void parseSinaHKFields() {
        QuoteItem item = QuoteService.parseSinaHK(
                new String[]{"hk00700", "腾讯控股", "380.0", "378.0", "385.0", "375.0", "382.0"}, "00700");
        assertNotNull(item);
        assertEquals("腾讯控股", item.getName());
        assertEquals(382.0, item.getPrice(), 0.0001);
        assertEquals(378.0, item.getClosePrice(), 0.0001);
        assertEquals(4.0, item.getChangeAmount(), 0.0001);
        assertEquals(4.0 / 378.0 * 100, item.getChangePercent(), 0.0001);
        assertEquals(380.0, item.getOpenPrice(), 0.0001);
        assertEquals(385.0, item.getHighPrice(), 0.0001);
        assertEquals(375.0, item.getLowPrice(), 0.0001);

        assertNull(QuoteService.parseSinaHK(new String[]{"hk00700", ""}, "00700"));
    }

    @Test
    public void parseSinaUSRegularAndOvernightFields() {
        String[] regular = filledFields(12);
        regular[0] = "苹果";
        regular[1] = "200.0";
        regular[2] = "1.5";
        regular[4] = "3.0";
        regular[5] = "198.0";
        regular[6] = "201.0";
        regular[7] = "197.0";
        QuoteItem item = QuoteService.parseSinaUS(regular, "AAPL", false);
        assertNotNull(item);
        assertEquals("苹果", item.getName());
        assertEquals(200.0, item.getPrice(), 0.0001);
        assertEquals(1.5, item.getChangePercent(), 0.0001);
        assertEquals(3.0, item.getChangeAmount(), 0.0001);
        assertEquals(197.0, item.getClosePrice(), 0.0001);
        assertFalse(item.isOvernight());

        String[] overnight = filledFields(24);
        overnight[0] = "苹果";
        overnight[1] = "200.0";
        overnight[2] = "1.5";
        overnight[4] = "3.0";
        overnight[5] = "198.0";
        overnight[6] = "201.0";
        overnight[7] = "197.0";
        overnight[21] = "205.0";
        overnight[22] = "2.5";
        overnight[23] = "5.0";
        QuoteItem usNight = QuoteService.parseSinaUS(overnight, "AAPL", true);
        assertEquals(205.0, usNight.getPrice(), 0.0001);
        assertEquals(2.5, usNight.getChangePercent(), 0.0001);
        assertEquals(5.0, usNight.getChangeAmount(), 0.0001);
        assertTrue(usNight.isOvernight());

        // 隔夜字段缺失或 <=0 时回退常规字段
        overnight[21] = "0";
        QuoteItem fallback = QuoteService.parseSinaUS(overnight, "AAPL", true);
        assertEquals(200.0, fallback.getPrice(), 0.0001);
        assertFalse(fallback.isOvernight());

        // 非隔夜时段即使有 21-23 字段也不覆盖
        overnight[21] = "205.0";
        QuoteItem day = QuoteService.parseSinaUS(overnight, "AAPL", false);
        assertEquals(200.0, day.getPrice(), 0.0001);
        assertFalse(day.isOvernight());

        assertNull(QuoteService.parseSinaUS(new String[]{"", "1"}, "AAPL", false));
    }

    @Test
    public void parseGoldFields() {
        String[] fields = filledFields(16);
        fields[0] = "2650.5";
        fields[2] = "2640.0";
        fields[3] = "2660.0";
        fields[5] = "2630.0";
        fields[7] = "2635.0";
        fields[13] = "伦敦金";
        QuoteItem item = QuoteService.parseGoldFields(fields, "XAU");
        assertNotNull(item);
        assertEquals("XAU", item.getCode());
        assertEquals("伦敦金", item.getName());
        assertEquals(2650.5, item.getPrice(), 0.0001);
        assertEquals(2635.0, item.getClosePrice(), 0.0001);
        assertEquals(15.5, item.getChangeAmount(), 0.0001);
        assertEquals(15.5 / 2635.0 * 100, item.getChangePercent(), 0.0001);
        assertEquals(2640.0, item.getOpenPrice(), 0.0001);
        assertEquals(2660.0, item.getHighPrice(), 0.0001);
        assertEquals(2630.0, item.getLowPrice(), 0.0001);

        String[] noName = filledFields(16);
        noName[0] = "1.0";
        assertEquals("XAU", QuoteService.parseGoldFields(noName, "XAU").getName());
        assertNull(QuoteService.parseGoldFields(filledFields(7), "XAU"));
    }
}
