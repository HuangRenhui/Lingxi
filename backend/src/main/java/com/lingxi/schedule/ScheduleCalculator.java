package com.lingxi.schedule;

import com.lingxi.entity.AiTask;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 按任务调度配置计算下次运行时间。
 */
public final class ScheduleCalculator {

    private static final LocalTime DEFAULT_TIME = LocalTime.of(9, 0);

    private ScheduleCalculator() {
    }

    public static LocalDateTime next(AiTask task, LocalDateTime from) {
        ZoneId zone = resolveZone(task.getTimezone());
        LocalDateTime cursor = from.atZone(ZoneId.systemDefault()).withZoneSameInstant(zone).toLocalDateTime();
        String type = task.getScheduleType() == null ? "DAILY" : task.getScheduleType();
        LocalDateTime next = switch (type) {
            case "INTERVAL" -> cursor.plusMinutes(intervalMinutes(task));
            case "HOURLY" -> cursor.withMinute(0).withSecond(0).withNano(0).plusHours(1);
            case "WEEKLY" -> weekly(task, cursor);
            case "CRON" -> cron(task, cursor);
            default -> daily(task, cursor);
        };
        Integer jitter = task.getJitterSeconds();
        if (jitter != null && jitter > 0) {
            next = next.plusSeconds(ThreadLocalRandom.current().nextInt(Math.min(jitter, 60) + 1));
        }
        return next.atZone(zone).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    private static ZoneId resolveZone(String timezone) {
        try {
            return StringUtils.hasText(timezone) ? ZoneId.of(timezone) : ZoneId.systemDefault();
        } catch (Exception ex) {
            return ZoneId.systemDefault();
        }
    }

    private static long intervalMinutes(AiTask task) {
        Integer minutes = task.getIntervalMinutes();
        return minutes == null || minutes < 1 ? 60L : minutes;
    }

    private static LocalDateTime daily(AiTask task, LocalDateTime cursor) {
        LocalDateTime candidate = cursor.toLocalDate().atTime(parseTime(task.getExecuteTime()));
        return candidate.isAfter(cursor) ? candidate : candidate.plusDays(1);
    }

    private static LocalDateTime weekly(AiTask task, LocalDateTime cursor) {
        Set<Integer> days = parseDays(task.getWeekDays());
        LocalTime time = parseTime(task.getExecuteTime());
        for (int offset = 0; offset <= 7; offset++) {
            LocalDate date = cursor.toLocalDate().plusDays(offset);
            if (!days.contains(date.getDayOfWeek().getValue())) {
                continue;
            }
            LocalDateTime candidate = date.atTime(time);
            if (candidate.isAfter(cursor)) {
                return candidate;
            }
        }
        return cursor.plusWeeks(1);
    }

    private static LocalDateTime cron(AiTask task, LocalDateTime cursor) {
        if (!StringUtils.hasText(task.getCronExpr())) {
            return cursor.plusDays(1);
        }
        try {
            LocalDateTime next = CronExpression.parse(task.getCronExpr()).next(cursor);
            return next == null ? cursor.plusDays(1) : next;
        } catch (IllegalArgumentException ex) {
            return cursor.plusDays(1);
        }
    }

    private static LocalTime parseTime(String value) {
        if (!StringUtils.hasText(value)) {
            return DEFAULT_TIME;
        }
        try {
            return LocalTime.parse(value.trim());
        } catch (DateTimeParseException ex) {
            return DEFAULT_TIME;
        }
    }

    private static Set<Integer> parseDays(String value) {
        Set<Integer> days = new HashSet<>();
        if (StringUtils.hasText(value)) {
            for (String segment : value.split(",")) {
                try {
                    int day = Integer.parseInt(segment.trim());
                    if (day >= 1 && day <= 7) {
                        days.add(day);
                    }
                } catch (NumberFormatException ignored) {
                    // 非法值直接忽略，任务创建时已有白名单校验
                }
            }
        }
        return days.isEmpty() ? Set.of(1) : days;
    }
}
