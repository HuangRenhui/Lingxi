package com.lingxi.schedule;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 模型输出中的工具调用协议解析。
 *
 * <p>识别两种标记：{@code <<FINAL>>...<</FINAL>>} 与
 * {@code <<TOOL:SKILL:123>>参数<</TOOL>>}；没有标记时整段内容视为最终回复。</p>
 */
public final class TaskToolCallParser {

    private static final Pattern FINAL = Pattern.compile("<<FINAL>>([\\s\\S]*?)<</FINAL>>");
    private static final Pattern TOOL =
            Pattern.compile("<<TOOL:(SKILL|MCP):(\\d+)>>([\\s\\S]*?)<</TOOL>>");

    private TaskToolCallParser() {
    }

    public static Parsed parse(String content) {
        String text = content == null ? "" : content;
        Matcher finalMatcher = FINAL.matcher(text);
        if (finalMatcher.find()) {
            return Parsed.finalAnswer(finalMatcher.group(1).trim());
        }
        Matcher toolMatcher = TOOL.matcher(text);
        if (toolMatcher.find()) {
            return Parsed.tool(toolMatcher.group(1),
                    Long.parseLong(toolMatcher.group(2)),
                    toolMatcher.group(3).trim());
        }
        return Parsed.finalAnswer(text.trim());
    }

    public static final class Parsed {
        private final Kind kind;
        private final String finalContent;
        private final String toolType;
        private final Long toolId;
        private final String arguments;

        private Parsed(Kind kind, String finalContent, String toolType, Long toolId, String arguments) {
            this.kind = kind;
            this.finalContent = finalContent;
            this.toolType = toolType;
            this.toolId = toolId;
            this.arguments = arguments;
        }

        private static Parsed finalAnswer(String content) {
            return new Parsed(Kind.FINAL, content, null, null, null);
        }

        private static Parsed tool(String type, Long id, String arguments) {
            return new Parsed(Kind.TOOL, null, type, id, arguments);
        }

        public Kind getKind() {
            return kind;
        }

        public String getFinalContent() {
            return finalContent;
        }

        public String getToolType() {
            return toolType;
        }

        public Long getToolId() {
            return toolId;
        }

        public String getArguments() {
            return arguments;
        }
    }

    public enum Kind {
        FINAL,
        TOOL
    }
}
