package com.zhixing.controller;

import com.zhixing.common.R;
import com.zhixing.dto.Vo;
import com.zhixing.security.UserContext;
import com.zhixing.service.TodayService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/today")
@RequiredArgsConstructor
public class TodayController {

    private final TodayService todayService;

    @GetMapping
    public R<Vo.Today> today() {
        return R.ok(todayService.today(UserContext.requireUserId()));
    }

    @PostMapping("/habits/{habitId}/toggle")
    public R<Vo.Today> toggle(@PathVariable Long habitId,
                              @RequestParam(required = false) Integer done,
                              @RequestParam(required = false)
                              @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return R.ok(todayService.toggleHabit(UserContext.requireUserId(), habitId, done, date));
    }
}
