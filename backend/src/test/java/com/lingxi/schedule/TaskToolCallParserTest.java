package com.lingxi.schedule;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class TaskToolCallParserTest {

    @Test
    void parsesFinalMarker() {
        TaskToolCallParser.Parsed parsed = TaskToolCallParser.parse("前置说明<<FINAL>>最终答案<</FINAL>>");

        assertEquals(TaskToolCallParser.Kind.FINAL, parsed.getKind());
        assertEquals("最终答案", parsed.getFinalContent());
        assertNull(parsed.getToolId());
    }

    @Test
    void parsesSkillToolMarker() {
        TaskToolCallParser.Parsed parsed =
                TaskToolCallParser.parse("<<TOOL:SKILL:123>>{\"query\":\"天气\"}<</TOOL>>");

        assertEquals(TaskToolCallParser.Kind.TOOL, parsed.getKind());
        assertEquals("SKILL", parsed.getToolType());
        assertEquals(123L, parsed.getToolId());
        assertEquals("{\"query\":\"天气\"}", parsed.getArguments());
    }

    @Test
    void plainTextIsFinalAnswer() {
        TaskToolCallParser.Parsed parsed = TaskToolCallParser.parse("普通回复");

        assertEquals(TaskToolCallParser.Kind.FINAL, parsed.getKind());
        assertEquals("普通回复", parsed.getFinalContent());
    }
}
