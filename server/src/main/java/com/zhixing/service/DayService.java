package com.zhixing.service;

import com.zhixing.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/** 业务日计算：默认凌晨 4 点前仍算前一天 */
@Service
@RequiredArgsConstructor
public class DayService {

    private final AppProperties props;

    public ZoneId zone() {
        return ZoneId.of(props.getZone());
    }

    public LocalDate bizDate(Integer resetHour) {
        int hour = resetHour == null ? 4 : resetHour;
        return LocalDateTime.now(zone()).minusHours(hour).toLocalDate();
    }

    public boolean isCurrent(LocalDate date, Integer resetHour) {
        return date != null && date.equals(bizDate(resetHour));
    }

    /** 处于跨日宽限期内：当前钟点尚未过重置点，仍算前一业务日 */
    public boolean inGrace(Integer resetHour) {
        int hour = resetHour == null ? 4 : resetHour;
        return LocalDateTime.now(zone()).getHour() < hour;
    }

    public LocalDate today() {
        return LocalDate.now(zone());
    }
}
