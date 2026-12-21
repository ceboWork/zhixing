package com.zhixing.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zhixing.dto.Vo;
import com.zhixing.entity.CheckinRecord;
import com.zhixing.entity.DailyStudyPlan;
import com.zhixing.entity.HabitItem;
import com.zhixing.entity.HabitLog;
import com.zhixing.mapper.CheckinRecordMapper;
import com.zhixing.mapper.HabitLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 打卡判定：生活（必做习惯全部完成）且 学习（四个内容池各自「复习位全清 + 新学位达 60%」，空池豁免）→ 完整打卡。
 * status: 0 未打卡 / 1 半打卡 / 2 完整打卡
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CheckinService {

    public static final int NONE = 0;
    public static final int HALF = 1;
    public static final int FULL = 2;
    /** 新学位达标线（百分比），复习位另算且必须全清 */
    public static final int NEW_PASS_PERCENT = 60;

    private final CheckinRecordMapper checkinMapper;
    private final HabitLogMapper habitLogMapper;
    private final SettingService settingService;
    private final PlanService planService;
    private final DayService dayService;

    public CheckinRecord recompute(Long userId, LocalDate bizDate) {
        CheckinRecord record = find(userId, bizDate);
        boolean lifeDone = lifeCompleted(userId, bizDate);
        boolean studyDone = studyCompleted(userId, bizDate);
        int status = lifeDone && studyDone ? FULL : (lifeDone || studyDone ? HALF : NONE);

        if (record == null) {
            record = new CheckinRecord();
            record.setUserId(userId);
            record.setBizDate(bizDate);
            record.setCompletedAt(null);
            try {
                fillAndInsert(record, lifeDone, studyDone, status);
                return record;
            } catch (DuplicateKeyException e) {
                record = find(userId, bizDate);
            }
        }
        record.setLifeDone(lifeDone ? 1 : 0);
        record.setStudyDone(studyDone ? 1 : 0);
        record.setStatus(status);
        if (status == FULL && record.getCompletedAt() == null) {
            record.setCompletedAt(LocalDateTime.now());
        }
        if (status != FULL) {
            record.setCompletedAt(null);
        }
        checkinMapper.updateById(record);
        return record;
    }

    private void fillAndInsert(CheckinRecord record, boolean lifeDone, boolean studyDone, int status) {
        record.setLifeDone(lifeDone ? 1 : 0);
        record.setStudyDone(studyDone ? 1 : 0);
        record.setStatus(status);
        if (status == FULL) {
            record.setCompletedAt(LocalDateTime.now());
        }
        checkinMapper.insert(record);
    }

    public CheckinRecord find(Long userId, LocalDate bizDate) {
        return checkinMapper.selectOne(Wrappers.<CheckinRecord>lambdaQuery()
                .eq(CheckinRecord::getUserId, userId)
                .eq(CheckinRecord::getBizDate, bizDate));
    }

    public int statusOf(Long userId, LocalDate bizDate) {
        CheckinRecord record = find(userId, bizDate);
        return record == null ? NONE : record.getStatus();
    }

    public boolean lifeCompleted(Long userId, LocalDate bizDate) {
        List<HabitItem> required = new ArrayList<>();
        for (HabitItem item : settingService.habits(userId)) {
            if (item.getRequired() != null && item.getRequired() == 1) {
                required.add(item);
            }
        }
        if (required.isEmpty()) {
            return false;
        }
        Set<Long> doneIds = new HashSet<>();
        for (HabitLog log : habitLogMapper.selectList(Wrappers.<HabitLog>lambdaQuery()
                .eq(HabitLog::getUserId, userId)
                .eq(HabitLog::getBizDate, bizDate)
                .eq(HabitLog::getDone, 1))) {
            doneIds.add(log.getHabitItemId());
        }
        for (HabitItem item : required) {
            if (!doneIds.contains(item.getId())) {
                return false;
            }
        }
        return true;
    }

    public boolean studyCompleted(Long userId, LocalDate bizDate) {
        DailyStudyPlan plan = planService.ensure(userId, bizDate);
        if (plan == null) {
            return false;
        }
        Set<Long> gradedCards = planService.gradedCardIds(userId, bizDate);
        Set<Long> gradedQuestions = planService.gradedQuestionIds(userId, bizDate);
        int total = planService.planCardIds(plan).size() + planService.planQuestionIds(plan).size()
                + planService.planProjectCardIds(plan).size() + planService.planProjectQuestionIds(plan).size();
        if (total == 0) {
            return false;
        }
        return poolPassed(stat(planService.planCardIds(plan), planService.planCardReviewIds(plan), gradedCards))
                && poolPassed(stat(planService.planQuestionIds(plan), planService.planQuestionReviewIds(plan), gradedQuestions))
                && poolPassed(stat(planService.planProjectCardIds(plan), planService.planProjectCardReviewIds(plan), gradedCards))
                && poolPassed(stat(planService.planProjectQuestionIds(plan), planService.planProjectQuestionReviewIds(plan), gradedQuestions));
    }

    /**
     * 拆出「复习位 / 新学位」两笔账：
     * 复习位取计划行的 review ids，新学位取剩余位，完成数以当日自评记录为准。
     */
    public Vo.PoolStat stat(List<Long> planIds, List<Long> reviewIds, Set<Long> graded) {
        Set<Long> reviews = new HashSet<>(reviewIds);
        Vo.PoolStat stat = new Vo.PoolStat();
        for (Long id : planIds) {
            if (reviews.contains(id)) {
                stat.setReviewTotal(stat.getReviewTotal() + 1);
                if (graded.contains(id)) {
                    stat.setReviewDone(stat.getReviewDone() + 1);
                }
            } else {
                stat.setNewTotal(stat.getNewTotal() + 1);
                if (graded.contains(id)) {
                    stat.setNewDone(stat.getNewDone() + 1);
                }
            }
        }
        stat.setNewNeed((int) Math.ceil(stat.getNewTotal() * NEW_PASS_PERCENT / 100.0));
        return stat;
    }

    /** 打卡门槛：复习位全清 + 新学位达 60%；当日没有安排内容的池自动豁免 */
    public boolean poolPassed(Vo.PoolStat stat) {
        return stat.getReviewDone() >= stat.getReviewTotal()
                && stat.getNewDone() >= stat.getNewNeed();
    }

    /** 当前连击：完整打卡连续天数，今天尚未完成不清零（从昨天起算） */
    public int streak(Long userId, LocalDate bizDate) {
        Set<LocalDate> full = fullDates(userId);
        LocalDate cursor = full.contains(bizDate) ? bizDate : bizDate.minusDays(1);
        int count = 0;
        while (full.contains(cursor)) {
            count++;
            cursor = cursor.minusDays(1);
        }
        return count;
    }

    public int longestStreak(Long userId) {
        List<LocalDate> dates = new ArrayList<>(fullDates(userId));
        Collections.sort(dates);
        int best = 0;
        int run = 0;
        LocalDate prev = null;
        for (LocalDate date : dates) {
            run = prev != null && date.equals(prev.plusDays(1)) ? run + 1 : 1;
            best = Math.max(best, run);
            prev = date;
        }
        return best;
    }

    public int totalFull(Long userId) {
        return fullDates(userId).size();
    }

    public Set<LocalDate> fullDates(Long userId) {
        Set<LocalDate> dates = new HashSet<>();
        for (CheckinRecord record : checkinMapper.selectList(Wrappers.<CheckinRecord>lambdaQuery()
                .eq(CheckinRecord::getUserId, userId)
                .eq(CheckinRecord::getStatus, FULL)
                .select(CheckinRecord::getBizDate))) {
            dates.add(record.getBizDate());
        }
        return dates;
    }

    public List<CheckinRecord> recordsBetween(Long userId, LocalDate from, LocalDate to) {
        return checkinMapper.selectList(Wrappers.<CheckinRecord>lambdaQuery()
                .eq(CheckinRecord::getUserId, userId)
                .ge(CheckinRecord::getBizDate, from)
                .le(CheckinRecord::getBizDate, to));
    }

    public LocalDate currentBizDate(Long userId) {
        return dayService.bizDate(settingService.resetHour(userId));
    }
}
