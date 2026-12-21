package com.zhixing.controller;

import com.zhixing.common.R;
import com.zhixing.dto.Vo;
import com.zhixing.security.UserContext;
import com.zhixing.service.CalendarService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/calendar")
@RequiredArgsConstructor
public class CalendarController {

    private final CalendarService calendarService;

    @GetMapping("/month")
    public R<Vo.Month> month(@RequestParam(required = false) String ym) {
        return R.ok(calendarService.month(UserContext.requireUserId(), ym));
    }

    @GetMapping("/day")
    public R<Vo.DayDetail> day(@RequestParam
                               @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return R.ok(calendarService.day(UserContext.requireUserId(), date));
    }
}
