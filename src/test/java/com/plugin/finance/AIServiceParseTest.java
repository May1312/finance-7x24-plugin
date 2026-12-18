package com.plugin.finance;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AIServiceParseTest {

    private static final String[] EMPTY_DELTA = {"", ""};

    @Test
    public void parseDeltaPartsHandlesStandardAndAlternativeCarriers() {
        assertArrayEquals(new String[]{"你好", ""},
                AIService.parseDeltaParts("{\"choices\":[{\"delta\":{\"content\":\"你好\"}}]}"));
        assertArrayEquals(new String[]{"", "思考"},
                AIService.parseDeltaParts("{\"choices\":[{\"delta\":{\"content\":\"\",\"reasoning_content\":\"思考\"}}]}"));
        assertArrayEquals(new String[]{"", "推理"},
                AIService.parseDeltaParts("{\"choices\":[{\"delta\":{\"reasoning\":\"推理\"}}]}"));
        assertArrayEquals(new String[]{"整包", ""},
                AIService.parseDeltaParts("{\"choices\":[{\"message\":{\"content\":\"整包\"}}]}"));
        assertArrayEquals(new String[]{"旧式", ""},
                AIService.parseDeltaParts("{\"choices\":[{\"text\":\"旧式\"}]}"));
        assertArrayEquals(new String[]{"多模态", ""},
                AIService.parseDeltaParts("{\"choices\":[{\"delta\":{\"content\":"
                        + "[{\"type\":\"text\",\"text\":\"多\"},{\"type\":\"text\",\"text\":\"模态\"}]}}]}"));

        assertArrayEquals(EMPTY_DELTA, AIService.parseDeltaParts("{\"choices\":[]}"));
        assertArrayEquals(EMPTY_DELTA, AIService.parseDeltaParts("{\"choices\":[{\"delta\":{}}]}"));
        assertArrayEquals(EMPTY_DELTA, AIService.parseDeltaParts("not json"));
    }

    @Test
    public void parseFinishReasonVariants() {
        assertEquals("stop", AIService.parseFinishReason(
                "{\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}"));
        assertEquals("length", AIService.parseFinishReason(
                "{\"choices\":[{\"delta\":{},\"finish_reason\":\"length\"}]}"));
        assertNull(AIService.parseFinishReason(
                "{\"choices\":[{\"delta\":{}}]}"));
        assertNull(AIService.parseFinishReason(
                "{\"choices\":[{\"delta\":{},\"finish_reason\":null}]}"));
        assertNull(AIService.parseFinishReason("not json"));
    }

    @Test
    public void stripMarkdownRemovesFormattingSymbols() {
        assertEquals("一句话综述\n要点", AIService.stripMarkdown("**一句话综述**\n`要点`"));
        assertEquals("标题\n正文", AIService.stripMarkdown("## 标题\n正文"));
        assertEquals("段落\n\n段落2", AIService.stripMarkdown("段落\n\n\n\n段落2"));
        assertEquals("", AIService.stripMarkdown(null));
    }

    @Test
    public void contentAnchorsAndPreambleHandling() {
        assertEquals("【一句话综述】市场今日震荡上行，量能温和放大",
                AIService.stripPreamble("思考草稿\n【一句话综述】市场今日震荡上行，量能温和放大"));
        assertEquals(AIService.INVALID_CONTENT_HINT,
                AIService.stripPreamble("i need to answer the user with this format and then continue thinking about details"));
        assertEquals("普通回答内容", AIService.stripPreamble("普通回答内容"));

        String twoDrafts = "【一句话综述】草稿\n【一句话综述】定稿";
        assertEquals("【一句话综述】定稿", AIService.keepLastDraft(twoDrafts));
        assertEquals("无锚点文本", AIService.keepLastDraft("无锚点文本"));

        String reasoned = "we need answer first char must be 【 but not yet\n【一句话综述】正文内容足够长足够长足够长";
        assertEquals("【一句话综述】正文内容足够长足够长足够长", AIService.trimPreambleOnly(reasoned));
        assertEquals("正文行", AIService.dropPreambleLines("我需要遵守格式要求：先写三段\n正文行"));
        assertEquals("正文行", AIService.dropPreambleLines("let me think about this\n正文行"));

        assertTrue(AIService.isLikelyPreamble("i need to answer the user in chinese with three sections please"));
        assertTrue(AIService.isLikelyPreamble("让我重新梳理一下输出的格式要求"));
        assertFalse(AIService.isLikelyPreamble("【一句话综述】今天的市场震荡上行"));

        assertEquals(-1, AIService.indexOfContentStart("只有一段普通文字没有编号"));
        assertEquals(5, AIService.indexOfContentStart("前言前言\n【一句话综述】结论"));
        assertEquals(3, AIService.indexOfContentStart("前言\n1. 第一点内容"));
    }
}
