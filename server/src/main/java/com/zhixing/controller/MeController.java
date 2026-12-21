package com.zhixing.controller;

import com.zhixing.common.R;
import com.zhixing.dto.Req;
import com.zhixing.dto.Vo;
import com.zhixing.entity.HabitItem;
import com.zhixing.entity.UserSetting;
import com.zhixing.security.UserContext;
import com.zhixing.service.CalendarService;
import com.zhixing.service.SettingService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/me")
@RequiredArgsConstructor
public class MeController {

    private final SettingService settingService;
    private final CalendarService calendarService;

    @GetMapping("/settings")
    public R<UserSetting> settings() {
        return R.ok(settingService.getOrCreate(UserContext.requireUserId()));
    }

    @PutMapping("/settings")
    public R<UserSetting> updateSettings(@RequestBody Req.Settings req) {
        Long userId = UserContext.requireUserId();
        settingService.update(userId, req);
        return R.ok(settingService.getOrCreate(userId));
    }

    @GetMapping("/habits")
    public R<List<HabitItem>> habits() {
        return R.ok(settingService.habits(UserContext.requireUserId()));
    }

    @PostMapping("/habits")
    public R<HabitItem> addHabit(@RequestBody Req.HabitSave req) {
        return R.ok(settingService.saveHabit(UserContext.requireUserId(), null, req));
    }

    @PutMapping("/habits/{id}")
    public R<HabitItem> updateHabit(@PathVariable Long id, @RequestBody Req.HabitSave req) {
        return R.ok(settingService.saveHabit(UserContext.requireUserId(), id, req));
    }

    @DeleteMapping("/habits/{id}")
    public R<Void> removeHabit(@PathVariable Long id) {
        settingService.removeHabit(UserContext.requireUserId(), id);
        return R.ok();
    }

    @PostMapping("/habits/sort")
    public R<Void> sortHabits(@RequestBody Req.Sort req) {
        settingService.sortHabits(UserContext.requireUserId(), req.getIds());
        return R.ok();
    }

    @GetMapping("/templates")
    public R<List<Vo.TemplateRow>> templates() {
        return R.ok(settingService.templateRows());
    }

    @PostMapping("/template/{id}/apply")
    public R<UserSetting> applyTemplate(@PathVariable Long id) {
        Long userId = UserContext.requireUserId();
        settingService.applyTemplate(userId, settingService.templateById(id));
        return R.ok(settingService.getOrCreate(userId));
    }

    @GetMapping("/stats")
    public R<Vo.Stats> stats() {
        return R.ok(calendarService.stats(UserContext.requireUserId()));
    }
}
