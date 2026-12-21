package com.zhixing.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhixing.common.BizException;
import com.zhixing.dto.Req;
import com.zhixing.dto.Vo;
import com.zhixing.entity.HabitItem;
import com.zhixing.entity.ScheduleTemplate;
import com.zhixing.entity.UserSetting;
import com.zhixing.mapper.HabitItemMapper;
import com.zhixing.mapper.ScheduleTemplateMapper;
import com.zhixing.mapper.UserSettingMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class SettingService {

    private final UserSettingMapper settingMapper;
    private final HabitItemMapper habitMapper;
    private final ScheduleTemplateMapper templateMapper;
    private final ObjectMapper objectMapper;

    public UserSetting getOrCreate(Long userId) {
        UserSetting setting = settingMapper.selectOne(
                Wrappers.<UserSetting>lambdaQuery().eq(UserSetting::getUserId, userId));
        if (setting != null) {
            return setting;
        }
        setting = new UserSetting();
        setting.setUserId(userId);
        setting.setDailyQuestionCount(2);
        setting.setDailyCardCount(10);
        setting.setDailyProjectCardCount(4);
        setting.setDailyProjectQuestionCount(1);
        setting.setDayResetHour(4);
        setting.setCreatedAt(LocalDateTime.now());
        setting.setUpdatedAt(LocalDateTime.now());
        settingMapper.insert(setting);
        return setting;
    }

    public int resetHour(Long userId) {
        Integer hour = getOrCreate(userId).getDayResetHour();
        return hour == null ? 4 : hour;
    }

    public void update(Long userId, Req.Settings req) {
        UserSetting setting = getOrCreate(userId);
        if (req.getDailyQuestionCount() != null) {
            setting.setDailyQuestionCount(clamp(req.getDailyQuestionCount(), 0, 20));
        }
        if (req.getDailyCardCount() != null) {
            setting.setDailyCardCount(clamp(req.getDailyCardCount(), 0, 50));
        }
        if (req.getDailyProjectCardCount() != null) {
            setting.setDailyProjectCardCount(clamp(req.getDailyProjectCardCount(), 0, 20));
        }
        if (req.getDailyProjectQuestionCount() != null) {
            setting.setDailyProjectQuestionCount(clamp(req.getDailyProjectQuestionCount(), 0, 10));
        }
        if (req.getDayResetHour() != null) {
            setting.setDayResetHour(clamp(req.getDayResetHour(), 0, 5));
        }
        setting.setUpdatedAt(LocalDateTime.now());
        settingMapper.updateById(setting);
    }

    public List<HabitItem> habits(Long userId) {
        return habitMapper.selectList(Wrappers.<HabitItem>lambdaQuery()
                .eq(HabitItem::getUserId, userId)
                .eq(HabitItem::getStatus, 1)
                .orderByAsc(HabitItem::getSortOrder)
                .orderByAsc(HabitItem::getId));
    }

    public HabitItem saveHabit(Long userId, Long id, Req.HabitSave req) {
        if (req.getName() == null || req.getName().trim().isEmpty()) {
            throw new BizException("习惯名称不能为空");
        }
        HabitItem item = id == null ? new HabitItem() : habitMapper.selectById(id);
        if (item == null) {
            throw new BizException(404, "习惯项不存在");
        }
        item.setUserId(userId);
        item.setName(req.getName().trim());
        item.setIcon(req.getIcon() == null || req.getIcon().trim().isEmpty() ? "⭐" : req.getIcon().trim());
        item.setRequired(req.getRequired() == null ? 1 : (req.getRequired() > 0 ? 1 : 0));
        item.setRemindTime(req.getRemindTime());
        if (id == null) {
            item.setSortOrder(nextSortOrder(userId));
            item.setStatus(1);
            item.setCreatedAt(LocalDateTime.now());
            habitMapper.insert(item);
        } else {
            habitMapper.updateById(item);
        }
        return item;
    }

    public void removeHabit(Long userId, Long id) {
        HabitItem item = habitMapper.selectById(id);
        if (item == null || !item.getUserId().equals(userId)) {
            throw new BizException(404, "习惯项不存在");
        }
        item.setStatus(0);
        habitMapper.updateById(item);
    }

    public void sortHabits(Long userId, List<Long> ids) {
        if (ids == null) {
            return;
        }
        for (int i = 0; i < ids.size(); i++) {
            HabitItem item = habitMapper.selectById(ids.get(i));
            if (item != null && item.getUserId().equals(userId)) {
                item.setSortOrder(i);
                habitMapper.updateById(item);
            }
        }
    }

    public ScheduleTemplate defaultTemplate() {
        List<ScheduleTemplate> list = templateMapper.selectList(Wrappers.<ScheduleTemplate>lambdaQuery()
                .eq(ScheduleTemplate::getStatus, 1)
                .eq(ScheduleTemplate::getIsDefault, 1)
                .orderByAsc(ScheduleTemplate::getId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /** 用户可见的模版列表（仅启用项，默认模版在前） */
    public List<Vo.TemplateRow> templateRows() {
        List<Vo.TemplateRow> rows = new ArrayList<>();
        for (ScheduleTemplate template : templateMapper.selectList(Wrappers.<ScheduleTemplate>lambdaQuery()
                .eq(ScheduleTemplate::getStatus, 1)
                .orderByDesc(ScheduleTemplate::getIsDefault)
                .orderByAsc(ScheduleTemplate::getId))) {
            Vo.TemplateRow row = new Vo.TemplateRow();
            row.setId(template.getId());
            row.setName(template.getName());
            row.setItems(parseItems(template.getItems()));
            row.setDailyQuestionCount(template.getDailyQuestionCount());
            row.setDailyCardCount(template.getDailyCardCount());
            row.setDailyProjectCardCount(orDefault(template.getDailyProjectCardCount(), 4));
            row.setDailyProjectQuestionCount(orDefault(template.getDailyProjectQuestionCount(), 1));
            row.setDayResetHour(template.getDayResetHour());
            row.setIsDefault(template.getIsDefault());
            row.setStatus(template.getStatus());
            rows.add(row);
        }
        return rows;
    }

    public ScheduleTemplate templateById(Long id) {        ScheduleTemplate template = id == null ? null : templateMapper.selectById(id);
        if (template == null || template.getStatus() == null || template.getStatus() != 1) {
            throw new BizException(404, "模版不存在或已停用");
        }
        return template;
    }

    /** 套用模版：写入学习配置，并按名称补齐缺失的习惯项 */
    public void applyTemplate(Long userId, ScheduleTemplate template) {
        if (template == null) {
            return;
        }
        UserSetting setting = getOrCreate(userId);
        setting.setTemplateId(template.getId());
        setting.setDailyQuestionCount(template.getDailyQuestionCount());
        setting.setDailyCardCount(template.getDailyCardCount());
        setting.setDailyProjectCardCount(orDefault(template.getDailyProjectCardCount(), 4));
        setting.setDailyProjectQuestionCount(orDefault(template.getDailyProjectQuestionCount(), 1));
        setting.setDayResetHour(template.getDayResetHour());
        setting.setUpdatedAt(LocalDateTime.now());
        settingMapper.updateById(setting);

        Set<String> known = new HashSet<>();
        for (HabitItem item : habitMapper.selectList(Wrappers.<HabitItem>lambdaQuery()
                .eq(HabitItem::getUserId, userId))) {
            known.add(item.getName());
        }
        int order = habits(userId).size();
        for (Req.TemplateItem item : parseItems(template.getItems())) {
            if (item.getName() == null || item.getName().trim().isEmpty() || !known.add(item.getName().trim())) {
                continue;
            }
            HabitItem habit = new HabitItem();
            habit.setUserId(userId);
            habit.setName(item.getName().trim());
            habit.setIcon(item.getIcon() == null ? "⭐" : item.getIcon());
            habit.setSortOrder(order++);
            habit.setRequired(item.getRequired() == null ? 1 : item.getRequired());
            habit.setRemindTime(item.getTime());
            habit.setStatus(1);
            habit.setCreatedAt(LocalDateTime.now());
            habitMapper.insert(habit);
        }
    }

    public List<Req.TemplateItem> parseItems(String json) {
        if (json == null || json.trim().isEmpty()) {
            return new ArrayList<>();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Req.TemplateItem>>() {
            });
        } catch (Exception e) {
            log.warn("template items parse failed: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    public String writeItems(List<Req.TemplateItem> items) {
        try {
            return objectMapper.writeValueAsString(items == null ? Collections.emptyList() : items);
        } catch (Exception e) {
            throw new BizException("习惯条目格式不正确");
        }
    }

    private int nextSortOrder(Long userId) {
        return habits(userId).size();
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private int orDefault(Integer value, int fallback) {
        return value == null ? fallback : value;
    }
}
