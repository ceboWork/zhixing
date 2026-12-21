package com.zhixing.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zhixing.common.BizException;
import com.zhixing.dto.Vo;
import com.zhixing.entity.CheckinRecord;
import com.zhixing.entity.DailyStudyPlan;
import com.zhixing.entity.HabitItem;
import com.zhixing.entity.HabitLog;
import com.zhixing.entity.UserSetting;
import com.zhixing.mapper.CheckinRecordMapper;
import com.zhixing.mapper.HabitLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class TodayService {

    private final SettingService settingService;
    private final PlanService planService;
    private final CheckinService checkinService;
    private final StudyService studyService;
    private final HabitLogMapper habitLogMapper;
    private final CheckinRecordMapper checkinMapper;
    private final DayService dayService;

    public Vo.Today today(Long userId) {
        UserSetting setting = settingService.getOrCreate(userId);
        LocalDate bizDate = dayService.bizDate(setting.getDayResetHour());
        DailyStudyPlan plan = planService.ensure(userId, bizDate);
        CheckinRecord record = checkinService.recompute(userId, bizDate);

        List<HabitItem> habits = settingService.habits(userId);
        Set<Long> doneIds = doneHabitIds(userId, bizDate);

        Vo.Today vo = new Vo.Today();
        vo.setBizDate(bizDate);
        vo.setInGrace(dayService.inGrace(setting.getDayResetHour()));
        vo.setCheckinStatus(record == null ? CheckinService.NONE : record.getStatus());
        vo.setLifeDone(doneIds.size());
        vo.setLifeTotal(habits.size());
        vo.setCardDone(nz(plan.getCardDone()));
        vo.setCardTotal(nz(plan.getCardTotal()));
        vo.setQuestionDone(nz(plan.getQuestionDone()));
        vo.setQuestionTotal(nz(plan.getQuestionTotal()));
        vo.setProjectCardDone(nz(plan.getProjectCardDone()));
        vo.setProjectCardTotal(nz(plan.getProjectCardTotal()));
        vo.setProjectQuestionDone(nz(plan.getProjectQuestionDone()));
        vo.setProjectQuestionTotal(nz(plan.getProjectQuestionTotal()));
        vo.setStudyDone(vo.getCardDone() + vo.getQuestionDone()
                + vo.getProjectCardDone() + vo.getProjectQuestionDone());
        vo.setStudyTotal(vo.getCardTotal() + vo.getQuestionTotal()
                + vo.getProjectCardTotal() + vo.getProjectQuestionTotal());
        vo.setStreak(checkinService.streak(userId, bizDate));

        List<Vo.HabitRow> rows = new ArrayList<>();
        for (HabitItem item : habits) {
            Vo.HabitRow row = new Vo.HabitRow();
            row.setHabitId(item.getId());
            row.setName(item.getName());
            row.setIcon(item.getIcon());
            row.setRequired(item.getRequired());
            row.setDone(doneIds.contains(item.getId()) ? 1 : 0);
            rows.add(row);
        }
        vo.setHabits(rows);
        vo.setWeek(week(userId, bizDate));
        vo.setNextItem(studyService.nextItem(userId));
        return vo;
    }

    /** 本周（周一~周日）打卡点，未来日为 null */
    private List<Vo.WeekCell> week(Long userId, LocalDate bizDate) {
        LocalDate monday = bizDate.minusDays(bizDate.getDayOfWeek().getValue() - 1L);
        List<Vo.WeekCell> cells = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            LocalDate date = monday.plusDays(i);
            Vo.WeekCell cell = new Vo.WeekCell();
            cell.setDate(date);
            cell.setStatus(date.isAfter(bizDate) ? null : statusOf(userId, date));
            cells.add(cell);
        }
        return cells;
    }

    private Integer statusOf(Long userId, LocalDate date) {
        CheckinRecord record = checkinMapper.selectOne(Wrappers.<CheckinRecord>lambdaQuery()
                .eq(CheckinRecord::getUserId, userId)
                .eq(CheckinRecord::getBizDate, date));
        return record == null ? CheckinService.NONE : record.getStatus();
    }

    public Set<Long> doneHabitIds(Long userId, LocalDate bizDate) {
        Set<Long> ids = new HashSet<>();
        for (HabitLog log : habitLogMapper.selectList(Wrappers.<HabitLog>lambdaQuery()
                .eq(HabitLog::getUserId, userId)
                .eq(HabitLog::getBizDate, bizDate)
                .eq(HabitLog::getDone, 1))) {
            ids.add(log.getHabitItemId());
        }
        return ids;
    }

    /** 勾选/取消习惯完成；date 为空则按当前业务日 */
    public Vo.Today toggleHabit(Long userId, Long habitId, Integer done, LocalDate date) {
        HabitItem item = settingService.habits(userId).stream()
                .filter(h -> h.getId().equals(habitId))
                .findFirst()
                .orElseThrow(() -> new BizException(404, "习惯项不存在"));

        LocalDate bizDate = date != null ? date : dayService.bizDate(settingService.resetHour(userId));
        HabitLog log = habitLogMapper.selectOne(Wrappers.<HabitLog>lambdaQuery()
                .eq(HabitLog::getUserId, userId)
                .eq(HabitLog::getHabitItemId, habitId)
                .eq(HabitLog::getBizDate, bizDate));
        boolean value = done == null ? (log == null || log.getDone() != 1) : done == 1;
        if (log == null) {
            log = new HabitLog();
            log.setUserId(userId);
            log.setHabitItemId(item.getId());
            log.setBizDate(bizDate);
            log.setDone(value ? 1 : 0);
            log.setDoneAt(value ? LocalDateTime.now() : null);
            habitLogMapper.insert(log);
        } else {
            log.setDone(value ? 1 : 0);
            log.setDoneAt(value ? LocalDateTime.now() : null);
            habitLogMapper.updateById(log);
        }
        checkinService.recompute(userId, bizDate);
        return today(userId);
    }

    private int nz(Integer value) {
        return value == null ? 0 : value;
    }
}
