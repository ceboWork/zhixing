package com.zhixing.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zhixing.dto.Vo;
import com.zhixing.entity.Card;
import com.zhixing.entity.CheckinRecord;
import com.zhixing.entity.DailyStudyPlan;
import com.zhixing.entity.HabitItem;
import com.zhixing.entity.HabitLog;
import com.zhixing.mapper.CardMapper;
import com.zhixing.mapper.CardReviewMapper;
import com.zhixing.mapper.DailyStudyPlanMapper;
import com.zhixing.mapper.HabitLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class CalendarService {

    private final CheckinService checkinService;
    private final HabitLogMapper habitLogMapper;
    private final DailyStudyPlanMapper planMapper;
    private final CardMapper cardMapper;
    private final CardReviewMapper cardReviewMapper;
    private final SettingService settingService;
    private final DayService dayService;

    public Vo.Month month(Long userId, String ym) {
        YearMonth month = parse(ym);
        LocalDate bizDate = dayService.bizDate(settingService.resetHour(userId));
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();

        Map<LocalDate, Integer> statusByDate = new HashMap<>();
        for (CheckinRecord record : checkinService.recordsBetween(userId, from, to)) {
            statusByDate.put(record.getBizDate(), record.getStatus());
        }

        List<Vo.WeekCell> days = new ArrayList<>();
        int full = 0;
        int half = 0;
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            Integer status = date.isAfter(bizDate) ? null : statusByDate.getOrDefault(date, CheckinService.NONE);
            if (status != null && status == CheckinService.FULL) {
                full++;
            } else if (status != null && status == CheckinService.HALF) {
                half++;
            }
            Vo.WeekCell cell = new Vo.WeekCell();
            cell.setDate(date);
            cell.setStatus(status);
            days.add(cell);
        }

        Vo.Month vo = new Vo.Month();
        vo.setYm(month.toString());
        vo.setDays(days);
        vo.setFullCount(full);
        vo.setHalfCount(half);
        vo.setStreak(checkinService.streak(userId, bizDate));
        vo.setTotal(checkinService.totalFull(userId));
        return vo;
    }

    public Vo.DayDetail day(Long userId, LocalDate date) {
        CheckinRecord record = checkinService.find(userId, date);
        Vo.DayDetail vo = new Vo.DayDetail();
        vo.setDate(date);
        vo.setStatus(record == null ? CheckinService.NONE : record.getStatus());

        List<Long> habitIds = new ArrayList<>();
        Map<Long, HabitItem> items = new HashMap<>();
        for (HabitItem item : settingService.habits(userId)) {
            habitIds.add(item.getId());
            items.put(item.getId(), item);
        }
        Map<Long, HabitLog> logs = new HashMap<>();
        if (!habitIds.isEmpty()) {
            for (HabitLog log : habitLogMapper.selectList(Wrappers.<HabitLog>lambdaQuery()
                    .eq(HabitLog::getUserId, userId)
                    .eq(HabitLog::getBizDate, date)
                    .in(HabitLog::getHabitItemId, habitIds))) {
                logs.put(log.getHabitItemId(), log);
            }
        }
        List<Vo.HabitRow> rows = new ArrayList<>();
        for (Long id : habitIds) {
            HabitItem item = items.get(id);
            HabitLog log = logs.get(id);
            Vo.HabitRow row = new Vo.HabitRow();
            row.setHabitId(id);
            row.setName(item.getName());
            row.setIcon(item.getIcon());
            row.setRequired(item.getRequired());
            row.setDone(log != null && log.getDone() == 1 ? 1 : 0);
            row.setDoneAt(log == null ? null : log.getDoneAt());
            rows.add(row);
        }
        vo.setHabits(rows);

        DailyStudyPlan plan = planMapper.selectOne(Wrappers.<DailyStudyPlan>lambdaQuery()
                .eq(DailyStudyPlan::getUserId, userId)
                .eq(DailyStudyPlan::getBizDate, date));
        if (plan != null) {
            vo.setCardDone(nz(plan.getCardDone()));
            vo.setCardTotal(nz(plan.getCardTotal()));
            vo.setQuestionDone(nz(plan.getQuestionDone()));
            vo.setQuestionTotal(nz(plan.getQuestionTotal()));
            vo.setProjectCardDone(nz(plan.getProjectCardDone()));
            vo.setProjectCardTotal(nz(plan.getProjectCardTotal()));
            vo.setProjectQuestionDone(nz(plan.getProjectQuestionDone()));
            vo.setProjectQuestionTotal(nz(plan.getProjectQuestionTotal()));
        } else {
            vo.setCardDone(0);
            vo.setCardTotal(0);
            vo.setQuestionDone(0);
            vo.setQuestionTotal(0);
            vo.setProjectCardDone(0);
            vo.setProjectCardTotal(0);
            vo.setProjectQuestionDone(0);
            vo.setProjectQuestionTotal(0);
        }
        return vo;
    }

    public Vo.Stats stats(Long userId) {
        LocalDate bizDate = dayService.bizDate(settingService.resetHour(userId));
        YearMonth month = YearMonth.from(bizDate);
        Set<LocalDate> full = checkinService.fullDates(userId);
        int monthCount = 0;
        for (LocalDate date : full) {
            if (YearMonth.from(date).equals(month)) {
                monthCount++;
            }
        }
        int learnedCards = cardReviewMapper.selectLearnedCardIds(userId).size();
        long totalCards = cardMapper.selectCount(Wrappers.<Card>lambdaQuery().eq(Card::getStatus, 1));

        Vo.Stats vo = new Vo.Stats();
        vo.setTotal(full.size());
        vo.setStreak(checkinService.streak(userId, bizDate));
        vo.setLongest(checkinService.longestStreak(userId));
        vo.setMonthCount(monthCount);
        vo.setMonthRate((int) Math.round(monthCount * 100.0 / month.lengthOfMonth()));
        vo.setLearnedCards(learnedCards);
        vo.setTotalCards((int) totalCards);
        return vo;
    }

    private YearMonth parse(String ym) {
        if (ym != null && !ym.trim().isEmpty()) {
            try {
                return YearMonth.parse(ym.trim());
            } catch (DateTimeParseException ignored) {
                // 落回当月
            }
        }
        return YearMonth.from(dayService.bizDate(4));
    }

    private int nz(Integer value) {
        return value == null ? 0 : value;
    }
}
