package com.plugin.finance;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class CodeUtilsTest {

    @Test
    public void normalizeASharePrefixes() {
        assertEquals("sh600000", CodeUtils.normalize("600000"));
        assertEquals("sh900901", CodeUtils.normalize("900901"));
        assertEquals("sh500001", CodeUtils.normalize("500001"));
        assertEquals("sz000001", CodeUtils.normalize("000001"));
        assertEquals("sz300750", CodeUtils.normalize("300750"));
        assertEquals("sh600000", CodeUtils.normalize(" SH600000 "));
        assertEquals("sz000001", CodeUtils.normalize("sz000001"));
    }

    @Test
    public void normalizeOtherMarketsAndGold() {
        assertEquals("hk00700", CodeUtils.normalize("hk00700"));
        assertEquals("usaapl", CodeUtils.normalize("usAAPL"));
        assertEquals("xau", CodeUtils.normalize("xauusd"));
        assertEquals("xau", CodeUtils.normalize("gold"));
        assertEquals("xau", CodeUtils.normalize("hf_xau"));
        assertEquals("xag", CodeUtils.normalize("xag"));
    }

    @Test
    public void normalizeInvalidInput() {
        assertNull(CodeUtils.normalize(null));
        assertNull(CodeUtils.normalize(""));
        assertNull(CodeUtils.normalize("   "));
        assertNull(CodeUtils.normalize("abc"));
        assertNull(CodeUtils.normalize("12345"));
    }

    @Test
    public void stripPrefix() {
        assertEquals("600000", CodeUtils.stripPrefix("sh600000"));
        assertEquals("000001", CodeUtils.stripPrefix("sz000001"));
        assertEquals("00700", CodeUtils.stripPrefix("hk00700"));
        assertEquals("aapl", CodeUtils.stripPrefix("usaapl"));
        assertEquals("xau", CodeUtils.stripPrefix("xau"));
        assertNull(CodeUtils.stripPrefix(null));
    }

    @Test
    public void marketTypeFromCode() {
        assertEquals(MarketType.A, MarketType.fromCode("sh600000"));
        assertEquals(MarketType.A, MarketType.fromCode(null));
        assertEquals(MarketType.HK, MarketType.fromCode("hk00700"));
        assertEquals(MarketType.US, MarketType.fromCode("usaapl"));
        assertEquals(MarketType.GOLD, MarketType.fromCode("xau"));
        assertEquals(MarketType.GOLD, MarketType.fromCode("hf_xau"));
    }
}
