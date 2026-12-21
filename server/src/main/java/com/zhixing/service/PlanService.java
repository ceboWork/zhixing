package com.zhixing.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zhixing.common.BizException;
import com.zhixing.common.Csv;
import com.zhixing.entity.Card;
import com.zhixing.entity.CardGroup;
import com.zhixing.entity.CardReview;
import com.zhixing.entity.DailyStudyPlan;
import com.zhixing.entity.InterviewQuestion;
import com.zhixing.entity.QuestionLog;
import com.zhixing.entity.UserSetting;
import com.zhixing.mapper.CardGroupMapper;
import com.zhixing.mapper.CardMapper;
import com.zhixing.mapper.CardReviewMapper;
import com.zhixing.mapper.DailyStudyPlanMapper;
import com.zhixing.mapper.InterviewQuestionMapper;
import com.zhixing.mapper.QuestionLogMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * 每日学习计划：知识卡 / 项目卡 / 面试题 / 项目场景题 四个池各自抽题抽卡。
 * 两个原则：
 * 1) 分类全覆盖——题量下限等于该池的有效分类数（题量 >= MIN_CATEGORY_SIZE 且非「其他」），按分类轮转保证每类每天各 1 题；
 * 2) 复习必现——上一次自评「忘了/模糊」的内容进入复习位，优先占额并在计划行里单独记账，供打卡判定使用。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlanService {

    /** 池内题量不足该值的分类不占每日固定位（新开的小类先攒着） */
    public static final int MIN_CATEGORY_SIZE = 6;
    /** 兜底分类不参与全覆盖轮转 */
    public static final String MISC_CATEGORY = "其他";

    private final DailyStudyPlanMapper planMapper;
    private final CardMapper cardMapper;
    private final CardGroupMapper groupMapper;
    private final CardReviewMapper cardReviewMapper;
    private final QuestionLogMapper questionLogMapper;
    private final InterviewQuestionMapper questionMapper;
    private final SettingService settingService;
    private final DayService dayService;

    /** 一次抽题结果：ids 为当日全部安排，reviewIds 为其中必须做完的复习位 */
    public static class Draw {
        private final Set<Long> ids = new LinkedHashSet<>();
        private final Set<Long> reviewIds = new LinkedHashSet<>();

        public List<Long> ids() {
            return new ArrayList<>(ids);
        }

        public List<Long> reviewIds() {
            return new ArrayList<>(reviewIds);
        }
    }

    public DailyStudyPlan ensure(Long userId, LocalDate bizDate) {
        UserSetting setting = settingService.getOrCreate(userId);
        DailyStudyPlan plan = find(userId, bizDate);
        if (plan == null) {
            plan = new DailyStudyPlan();
            plan.setUserId(userId);
            plan.setBizDate(bizDate);
            applyDraw(plan, "question", drawQuestions(userId, bizDate, nz(setting.getDailyQuestionCount(), 2),
                    InterviewQuestion.TYPE_INTERVIEW));
            applyDraw(plan, "card", drawCards(userId, bizDate, nz(setting.getDailyCardCount(), 10), Card.TYPE_MEMORY));
            applyProjectDraws(plan, userId, bizDate, setting);
            plan.setUpdatedAt(LocalDateTime.now());
            try {
                planMapper.insert(plan);
            } catch (DuplicateKeyException e) {
                plan = find(userId, bizDate);
            }
            return plan;
        }
        return refreshStalePools(userId, bizDate, plan, setting);
    }

    public DailyStudyPlan find(Long userId, LocalDate bizDate) {
        return planMapper.selectOne(Wrappers.<DailyStudyPlan>lambdaQuery()
                .eq(DailyStudyPlan::getUserId, userId)
                .eq(DailyStudyPlan::getBizDate, bizDate));
    }

    public List<Long> planCardIds(DailyStudyPlan plan) {
        return plan == null ? Collections.emptyList() : Csv.parse(plan.getCardIds());
    }

    public List<Long> planQuestionIds(DailyStudyPlan plan) {
        return plan == null ? Collections.emptyList() : Csv.parse(plan.getQuestionIds());
    }

    public List<Long> planProjectCardIds(DailyStudyPlan plan) {
        return plan == null ? Collections.emptyList() : Csv.parse(plan.getProjectCardIds());
    }

    public List<Long> planProjectQuestionIds(DailyStudyPlan plan) {
        return plan == null ? Collections.emptyList() : Csv.parse(plan.getProjectQuestionIds());
    }

    public List<Long> planCardReviewIds(DailyStudyPlan plan) {
        return plan == null ? Collections.emptyList() : Csv.parse(plan.getCardReviewIds());
    }

    public List<Long> planQuestionReviewIds(DailyStudyPlan plan) {
        return plan == null ? Collections.emptyList() : Csv.parse(plan.getQuestionReviewIds());
    }

    public List<Long> planProjectCardReviewIds(DailyStudyPlan plan) {
        return plan == null ? Collections.emptyList() : Csv.parse(plan.getProjectCardReviewIds());
    }

    public List<Long> planProjectQuestionReviewIds(DailyStudyPlan plan) {
        return plan == null ? Collections.emptyList() : Csv.parse(plan.getProjectQuestionReviewIds());
    }

    /** 今日已自评的卡 */
    public Set<Long> gradedCardIds(Long userId, LocalDate bizDate) {
        Set<Long> ids = new LinkedHashSet<>();
        for (CardReview review : cardReviewMapper.selectList(Wrappers.<CardReview>lambdaQuery()
                .eq(CardReview::getUserId, userId)
                .eq(CardReview::getBizDate, bizDate)
                .select(CardReview::getCardId))) {
            ids.add(review.getCardId());
        }
        return ids;
    }

    /** 今日已自评的题 */
    public Set<Long> gradedQuestionIds(Long userId, LocalDate bizDate) {
        Set<Long> ids = new LinkedHashSet<>();
        for (QuestionLog log : questionLogMapper.selectList(Wrappers.<QuestionLog>lambdaQuery()
                .eq(QuestionLog::getUserId, userId)
                .eq(QuestionLog::getBizDate, bizDate)
                .select(QuestionLog::getQuestionId))) {
            ids.add(log.getQuestionId());
        }
        return ids;
    }

    public void markCardDone(Long planId) {
        DailyStudyPlan plan = require(planId);
        plan.setCardDone(Math.min(nz(plan.getCardTotal()), nz(plan.getCardDone()) + 1));
        touch(plan);
    }

    public void markQuestionDone(Long planId) {
        DailyStudyPlan plan = require(planId);
        plan.setQuestionDone(Math.min(nz(plan.getQuestionTotal()), nz(plan.getQuestionDone()) + 1));
        touch(plan);
    }

    public void markProjectCardDone(Long planId) {
        DailyStudyPlan plan = require(planId);
        plan.setProjectCardDone(Math.min(nz(plan.getProjectCardTotal()), nz(plan.getProjectCardDone()) + 1));
        touch(plan);
    }

    public void markProjectQuestionDone(Long planId) {
        DailyStudyPlan plan = require(planId);
        plan.setProjectQuestionDone(Math.min(nz(plan.getProjectQuestionTotal()), nz(plan.getProjectQuestionDone()) + 1));
        touch(plan);
    }

    /** 抽题逻辑升级后，把「还没开始做」的旧计划按新规则补抽一次；已经开始做的不动，历史日期更不动 */
    private DailyStudyPlan refreshStalePools(Long userId, LocalDate bizDate, DailyStudyPlan plan, UserSetting setting) {
        if (bizDate.isBefore(dayService.bizDate(settingService.resetHour(userId)))) {
            return plan;
        }
        boolean changed = false;
        if (plan.getQuestionReviewIds() == null && nz(plan.getQuestionDone()) == 0) {
            applyDraw(plan, "question", drawQuestions(userId, bizDate, nz(setting.getDailyQuestionCount(), 2),
                    InterviewQuestion.TYPE_INTERVIEW));
            changed = true;
        }
        if (plan.getCardReviewIds() == null && nz(plan.getCardDone()) == 0) {
            applyDraw(plan, "card", drawCards(userId, bizDate, nz(setting.getDailyCardCount(), 10), Card.TYPE_MEMORY));
            changed = true;
        }
        if (plan.getProjectCardIds() == null || (plan.getProjectCardReviewIds() == null && nz(plan.getProjectCardDone()) == 0)) {
            Draw draw = drawCards(userId, bizDate, nz(setting.getDailyProjectCardCount(), 4), Card.TYPE_PROJECT);
            plan.setProjectCardIds(Csv.join(draw.ids()));
            plan.setProjectCardReviewIds(Csv.join(draw.reviewIds()));
            plan.setProjectCardTotal(draw.ids().size());
            if (plan.getProjectCardDone() == null) {
                plan.setProjectCardDone(0);
            }
            changed = true;
        }
        if (plan.getProjectQuestionIds() == null || (plan.getProjectQuestionReviewIds() == null && nz(plan.getProjectQuestionDone()) == 0)) {
            Draw draw = drawQuestions(userId, bizDate, nz(setting.getDailyProjectQuestionCount(), 1),
                    InterviewQuestion.TYPE_SCENARIO);
            plan.setProjectQuestionIds(Csv.join(draw.ids()));
            plan.setProjectQuestionReviewIds(Csv.join(draw.reviewIds()));
            plan.setProjectQuestionTotal(draw.ids().size());
            if (plan.getProjectQuestionDone() == null) {
                plan.setProjectQuestionDone(0);
            }
            changed = true;
        }
        if (changed) {
            plan.setUpdatedAt(LocalDateTime.now());
            planMapper.updateById(plan);
        }
        return plan;
    }

    private void applyProjectDraws(DailyStudyPlan plan, Long userId, LocalDate bizDate, UserSetting setting) {
        Draw cards = drawCards(userId, bizDate, nz(setting.getDailyProjectCardCount(), 4), Card.TYPE_PROJECT);
        plan.setProjectCardIds(Csv.join(cards.ids()));
        plan.setProjectCardReviewIds(Csv.join(cards.reviewIds()));
        plan.setProjectCardTotal(cards.ids().size());
        plan.setProjectCardDone(0);
        Draw questions = drawQuestions(userId, bizDate, nz(setting.getDailyProjectQuestionCount(), 1),
                InterviewQuestion.TYPE_SCENARIO);
        plan.setProjectQuestionIds(Csv.join(questions.ids()));
        plan.setProjectQuestionReviewIds(Csv.join(questions.reviewIds()));
        plan.setProjectQuestionTotal(questions.ids().size());
        plan.setProjectQuestionDone(0);
    }

    private void applyDraw(DailyStudyPlan plan, String pool, Draw draw) {
        if ("question".equals(pool)) {
            plan.setQuestionIds(Csv.join(draw.ids()));
            plan.setQuestionReviewIds(Csv.join(draw.reviewIds()));
            plan.setQuestionTotal(draw.ids().size());
            plan.setQuestionDone(0);
        } else {
            plan.setCardIds(Csv.join(draw.ids()));
            plan.setCardReviewIds(Csv.join(draw.reviewIds()));
            plan.setCardTotal(draw.ids().size());
            plan.setCardDone(0);
        }
    }

    private DailyStudyPlan require(Long planId) {
        DailyStudyPlan plan = planMapper.selectById(planId);
        if (plan == null) {
            throw new BizException(500, "今日学习计划不存在");
        }
        return plan;
    }

    private void touch(DailyStudyPlan plan) {
        plan.setUpdatedAt(LocalDateTime.now());
        planMapper.updateById(plan);
    }

    /** 到期复习卡占满额度，剩余按「卡组轮转」补新卡，保证每天各卡组都有卡 */
    private Draw drawCards(Long userId, LocalDate bizDate, int size, int cardType) {
        Draw draw = new Draw();
        if (size <= 0) {
            return draw;
        }
        List<Long> due = cardReviewMapper.selectDueCardIds(userId, bizDate, cardType, size);
        for (Long id : due) {
            if (draw.ids.size() >= size) {
                break;
            }
            if (draw.ids.add(id)) {
                draw.reviewIds.add(id);
            }
        }
        List<Card> pool = cardMapper.selectList(Wrappers.<Card>lambdaQuery()
                .eq(Card::getStatus, 1)
                .eq(Card::getCardType, cardType)
                .and(w -> w.isNull(Card::getUserId).or().eq(Card::getUserId, userId)));
        if (pool.isEmpty()) {
            return draw;
        }
        Map<Long, CardReview> latest = latestCardReviews(userId, bizDate);
        Map<Long, String> groupNames = groupNameMap();
        Map<String, List<Long>> buckets = new TreeMap<>();
        for (Card card : pool) {
            String group = groupName(card.getGroupId(), groupNames);
            List<Long> list = buckets.get(group);
            if (list == null) {
                list = new ArrayList<>();
                buckets.put(group, list);
            }
            list.add(card.getId());
        }
        Comparator<Long> fresh = byLastReview(latest);
        for (List<Long> list : buckets.values()) {
            Collections.sort(list, fresh);
        }
        List<String> covering = new ArrayList<>();
        for (Map.Entry<String, List<Long>> entry : buckets.entrySet()) {
            if (!MISC_CATEGORY.equals(entry.getKey()) && entry.getValue().size() >= MIN_CATEGORY_SIZE) {
                covering.add(entry.getKey());
            }
        }
        roundRobin(buckets, covering, draw, Math.max(covering.size(), size) - draw.ids.size());
        return draw;
    }

    /** 复习位（昨日忘了/模糊）另加在配额之上，新学位按分类轮转每类 1 题 */
    private Draw drawQuestions(Long userId, LocalDate bizDate, int size, int qType) {
        Draw draw = new Draw();
        if (size <= 0) {
            return draw;
        }
        List<InterviewQuestion> pool = questionMapper.selectList(Wrappers.<InterviewQuestion>lambdaQuery()
                .eq(InterviewQuestion::getStatus, 1)
                .eq(InterviewQuestion::getQType, qType));
        if (pool.isEmpty()) {
            return draw;
        }
        Map<Long, QuestionLog> latest = latestQuestionLogs(userId, bizDate);
        Map<String, List<Long>> buckets = new TreeMap<>();
        List<Long> weak = new ArrayList<>();
        for (InterviewQuestion question : pool) {
            String category = blank(question.getCategory()) ? MISC_CATEGORY : question.getCategory().trim();
            List<Long> list = buckets.get(category);
            if (list == null) {
                list = new ArrayList<>();
                buckets.put(category, list);
            }
            list.add(question.getId());
            QuestionLog log = latest.get(question.getId());
            if (log != null && log.getGrade() != null && log.getGrade() <= StudyService.GRADE_VAGUE) {
                weak.add(question.getId());
            }
        }
        Comparator<Long> fresh = byLogDate(latest);
        for (List<Long> list : buckets.values()) {
            Collections.sort(list, fresh);
        }
        List<String> covering = new ArrayList<>();
        for (Map.Entry<String, List<Long>> entry : buckets.entrySet()) {
            if (!MISC_CATEGORY.equals(entry.getKey()) && entry.getValue().size() >= MIN_CATEGORY_SIZE) {
                covering.add(entry.getKey());
            }
        }
        // 复习位上限 = 覆盖分类数，防止长期欠账把整天吃光
        Collections.sort(weak, weakFirst(latest));
        int cap = Math.max(covering.size(), 1);
        for (Long id : weak) {
            if (draw.reviewIds.size() >= cap) {
                break;
            }
            if (draw.ids.add(id)) {
                draw.reviewIds.add(id);
            }
        }
        // 新学位独立成额：下限 = 覆盖分类数，用户设置更大时按设置执行，复习位另加在当日总量之上
        roundRobin(buckets, covering, draw, Math.max(covering.size(), size));
        return draw;
    }

    /** 先按 covering 顺序轮转，取完再按桶名顺序兜底补位 */
    private void roundRobin(Map<String, List<Long>> buckets, List<String> covering, Draw draw, int want) {
        if (want <= 0) {
            return;
        }
        int target = draw.ids.size() + want;
        int rank = 0;
        int maxSize = 0;
        for (List<Long> list : buckets.values()) {
            maxSize = Math.max(maxSize, list.size());
        }
        while (draw.ids.size() < target && rank < maxSize) {
            for (String key : covering) {
                List<Long> list = buckets.get(key);
                if (list != null && rank < list.size() && draw.ids.add(list.get(rank))) {
                    if (draw.ids.size() >= target) {
                        return;
                    }
                }
            }
            rank++;
        }
        for (Map.Entry<String, List<Long>> entry : buckets.entrySet()) {
            for (Long id : entry.getValue()) {
                if (draw.ids.size() >= target) {
                    return;
                }
                draw.ids.add(id);
            }
        }
    }

    /** 忘了排在模糊前面，同级按欠得越久越先 */
    private Comparator<Long> weakFirst(final Map<Long, QuestionLog> latest) {
        return new Comparator<Long>() {
            @Override
            public int compare(Long a, Long b) {
                QuestionLog la = latest.get(a);
                QuestionLog lb = latest.get(b);
                int ga = la == null || la.getGrade() == null ? 9 : la.getGrade();
                int gb = lb == null || lb.getGrade() == null ? 9 : lb.getGrade();
                if (ga != gb) {
                    return ga - gb;
                }
                if (la != null && lb != null) {
                    int byDate = la.getBizDate().compareTo(lb.getBizDate());
                    if (byDate != 0) {
                        return byDate;
                    }
                }
                return Long.compare(a, b);
            }
        };
    }

    /** 没做过的排前面，做过的按最近一次自评由早到晚 */
    private Comparator<Long> byLogDate(final Map<Long, QuestionLog> latest) {
        return new Comparator<Long>() {
            @Override
            public int compare(Long a, Long b) {
                QuestionLog la = latest.get(a);
                QuestionLog lb = latest.get(b);
                if (la == null && lb != null) {
                    return -1;
                }
                if (la != null && lb == null) {
                    return 1;
                }
                if (la != null) {
                    int byDate = la.getBizDate().compareTo(lb.getBizDate());
                    if (byDate != 0) {
                        return byDate;
                    }
                }
                return Long.compare(a, b);
            }
        };
    }

    private Comparator<Long> byLastReview(final Map<Long, CardReview> latest) {
        return new Comparator<Long>() {
            @Override
            public int compare(Long a, Long b) {
                CardReview ra = latest.get(a);
                CardReview rb = latest.get(b);
                if (ra == null && rb != null) {
                    return -1;
                }
                if (ra != null && rb == null) {
                    return 1;
                }
                if (ra != null) {
                    int byDate = ra.getBizDate().compareTo(rb.getBizDate());
                    if (byDate != 0) {
                        return byDate;
                    }
                }
                return Long.compare(a, b);
            }
        };
    }

    private Map<Long, QuestionLog> latestQuestionLogs(Long userId, LocalDate bizDate) {
        Map<Long, QuestionLog> latest = new HashMap<>();
        for (QuestionLog log : questionLogMapper.selectList(Wrappers.<QuestionLog>lambdaQuery()
                .eq(QuestionLog::getUserId, userId)
                .lt(QuestionLog::getBizDate, bizDate)
                .orderByAsc(QuestionLog::getId))) {
            latest.put(log.getQuestionId(), log);
        }
        return latest;
    }

    private Map<Long, CardReview> latestCardReviews(Long userId, LocalDate bizDate) {
        Map<Long, CardReview> latest = new HashMap<>();
        for (CardReview review : cardReviewMapper.selectList(Wrappers.<CardReview>lambdaQuery()
                .eq(CardReview::getUserId, userId)
                .lt(CardReview::getBizDate, bizDate)
                .orderByAsc(CardReview::getId))) {
            latest.put(review.getCardId(), review);
        }
        return latest;
    }

    private String groupName(Long groupId, Map<Long, String> groupNames) {
        if (groupId == null) {
            return MISC_CATEGORY;
        }
        String name = groupNames.get(groupId);
        return blank(name) ? MISC_CATEGORY : name;
    }

    private Map<Long, String> groupNameMap() {
        Map<Long, String> names = new HashMap<>();
        for (CardGroup group : groupMapper.selectList(null)) {
            names.put(group.getId(), group.getName());
        }
        return names;
    }

    private boolean blank(String text) {
        return text == null || text.trim().isEmpty();
    }

    private int nz(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private int nz(Integer value) {
        return value == null ? 0 : value;
    }
}
