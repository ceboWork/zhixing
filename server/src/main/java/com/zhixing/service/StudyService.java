package com.zhixing.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zhixing.common.BizException;
import com.zhixing.dto.Req;
import com.zhixing.dto.Vo;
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
import com.zhixing.mapper.InterviewQuestionMapper;
import com.zhixing.mapper.QuestionLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.TreeSet;

/** 学习页：四个内容池的当日计划、自评入库与浏览 */
@Service
@RequiredArgsConstructor
public class StudyService {

    /** 自评档位：0 忘了 / 1 模糊 / 2 记牢 */
    public static final int GRADE_FORGOT = 0;
    public static final int GRADE_VAGUE = 1;
    public static final int GRADE_REMEMBERED = 2;

    private static final int MAX_INTERVAL = 30;
    private static final List<String> POOL_KEYS = Arrays.asList("question", "card", "projectQuestion", "projectCard");
    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 200;

    private final PlanService planService;
    private final SettingService settingService;
    private final CheckinService checkinService;
    private final DayService dayService;
    private final CardMapper cardMapper;
    private final CardGroupMapper groupMapper;
    private final CardReviewMapper reviewMapper;
    private final InterviewQuestionMapper questionMapper;
    private final QuestionLogMapper questionLogMapper;

    public Vo.Plan plan(Long userId) {
        LocalDate bizDate = dayService.bizDate(settingService.resetHour(userId));
        DailyStudyPlan plan = planService.ensure(userId, bizDate);
        Set<Long> reviewedToday = planService.gradedCardIds(userId, bizDate);
        Set<Long> answeredToday = planService.gradedQuestionIds(userId, bizDate);
        Set<Long> cardReview = new HashSet<>(planService.planCardReviewIds(plan));
        Set<Long> questionReview = new HashSet<>(planService.planQuestionReviewIds(plan));
        Set<Long> projectCardReview = new HashSet<>(planService.planProjectCardReviewIds(plan));
        Set<Long> projectQuestionReview = new HashSet<>(planService.planProjectQuestionReviewIds(plan));
        Map<Long, CardGroup> groups = groupNameMap();

        Vo.Plan vo = new Vo.Plan();
        vo.setBizDate(bizDate);
        vo.setCardTotal(nz(plan.getCardTotal()));
        vo.setCardDone(nz(plan.getCardDone()));
        vo.setQuestionTotal(nz(plan.getQuestionTotal()));
        vo.setQuestionDone(nz(plan.getQuestionDone()));
        vo.setProjectCardTotal(nz(plan.getProjectCardTotal()));
        vo.setProjectCardDone(nz(plan.getProjectCardDone()));
        vo.setProjectQuestionTotal(nz(plan.getProjectQuestionTotal()));
        vo.setProjectQuestionDone(nz(plan.getProjectQuestionDone()));

        List<Card> memoryCards = cardsByIds(planService.planCardIds(plan));
        List<Card> projectCardRows = cardsByIds(planService.planProjectCardIds(plan));
        List<Long> allCardIds = new ArrayList<>();
        for (Card card : memoryCards) {
            allCardIds.add(card.getId());
        }
        for (Card card : projectCardRows) {
            allCardIds.add(card.getId());
        }
        Map<Long, CardReview> latestReviews = latestReviews(userId, allCardIds);

        List<Vo.PlanCard> cards = new ArrayList<>();
        for (Card card : memoryCards) {
            cards.add(cardRow(card, groups, reviewedToday, cardReview, latestReviews.get(card.getId())));
        }
        vo.setCards(cards);

        List<Vo.PlanCard> projectCards = new ArrayList<>();
        for (Card card : projectCardRows) {
            projectCards.add(cardRow(card, groups, reviewedToday, projectCardReview, latestReviews.get(card.getId())));
        }
        vo.setProjectCards(projectCards);

        List<Vo.PlanQuestion> questions = new ArrayList<>();
        for (InterviewQuestion question : questionsByIds(planService.planQuestionIds(plan))) {
            questions.add(questionRow(question, answeredToday, questionReview));
        }
        vo.setQuestions(questions);

        List<Vo.PlanQuestion> projectQuestions = new ArrayList<>();
        for (InterviewQuestion question : questionsByIds(planService.planProjectQuestionIds(plan))) {
            projectQuestions.add(questionRow(question, answeredToday, projectQuestionReview));
        }
        vo.setProjectQuestions(projectQuestions);

        vo.setCardStat(checkinService.stat(planService.planCardIds(plan), planService.planCardReviewIds(plan), reviewedToday));
        vo.setQuestionStat(checkinService.stat(planService.planQuestionIds(plan), planService.planQuestionReviewIds(plan), answeredToday));
        vo.setProjectCardStat(checkinService.stat(planService.planProjectCardIds(plan), planService.planProjectCardReviewIds(plan), reviewedToday));
        vo.setProjectQuestionStat(checkinService.stat(planService.planProjectQuestionIds(plan), planService.planProjectQuestionReviewIds(plan), answeredToday));
        markRequired(cards, vo.getCardStat());
        markRequired(projectCards, vo.getProjectCardStat());
        markQuestionRequired(questions, vo.getQuestionStat());
        markQuestionRequired(projectQuestions, vo.getProjectQuestionStat());
        int scheduled = vo.getCardStat().getReviewTotal() + vo.getProjectCardStat().getReviewTotal();
        vo.setReviewDebt(Math.max(0, reviewMapper.countDue(userId, bizDate) - scheduled));

        UserSetting setting = settingService.getOrCreate(userId);
        long pool = countCards(userId, Card.TYPE_MEMORY);
        long projectPool = countCards(userId, Card.TYPE_PROJECT);
        vo.setPoolSize((int) pool);
        vo.setPoolShort(vo.getCardTotal() < nz(setting.getDailyCardCount(), 10));
        vo.setProjectPoolSize((int) projectPool);
        vo.setProjectPoolShort(vo.getProjectCardTotal() < nz(setting.getDailyProjectCardCount(), 4));
        return vo;
    }

    /**
     * 连续考核队列：三段确定性排序——
     * ①各池未清复习位（池序 面试题→知识卡→场景题→项目卡，池内按计划序）
     * ②各池新学必做（前 newNeed 个）③剩余新学（可选加练）。
     * checkpoint 之前即打卡必做；已完成项仍返回（graded=1），由前端跳过。
     */
    public Vo.Queue queue(Long userId, String pool) {
        if (notBlank(pool) && !POOL_KEYS.contains(pool)) {
            throw new BizException("未知学习池：" + pool);
        }
        Vo.Plan plan = plan(userId);
        List<Vo.QueueItem> reviews = new ArrayList<>();
        List<Vo.QueueItem> news = new ArrayList<>();
        List<Vo.QueueItem> extras = new ArrayList<>();
        if (matchPool(pool, "question")) {
            appendQuestionPool(reviews, news, extras, "question", plan.getQuestions());
        }
        if (matchPool(pool, "card")) {
            appendCardPool(reviews, news, extras, "card", plan.getCards());
        }
        if (matchPool(pool, "projectQuestion")) {
            appendQuestionPool(reviews, news, extras, "projectQuestion", plan.getProjectQuestions());
        }
        if (matchPool(pool, "projectCard")) {
            appendCardPool(reviews, news, extras, "projectCard", plan.getProjectCards());
        }
        List<Vo.QueueItem> items = new ArrayList<>(reviews);
        items.addAll(news);
        items.addAll(extras);

        Vo.Queue vo = new Vo.Queue();
        vo.setBizDate(plan.getBizDate());
        vo.setCheckpoint(reviews.size() + news.size());
        vo.setItems(items);
        vo.setCardStat(plan.getCardStat());
        vo.setQuestionStat(plan.getQuestionStat());
        vo.setProjectCardStat(plan.getProjectCardStat());
        vo.setProjectQuestionStat(plan.getProjectQuestionStat());
        vo.setCheckinStatus(checkinService.statusOf(userId, plan.getBizDate()));
        return vo;
    }

    /** 今日页「下一项」：按池序找第一个未完成的打卡必做（复习位优先），全部完成返回 null */
    public Vo.NextItem nextItem(Long userId) {
        LocalDate bizDate = dayService.bizDate(settingService.resetHour(userId));
        DailyStudyPlan plan = planService.ensure(userId, bizDate);
        Set<Long> gradedCards = planService.gradedCardIds(userId, bizDate);
        Set<Long> gradedQuestions = planService.gradedQuestionIds(userId, bizDate);
        Vo.NextItem hit = nextInPool("question", planService.planQuestionIds(plan),
                planService.planQuestionReviewIds(plan), gradedQuestions);
        if (hit == null) {
            hit = nextInPool("card", planService.planCardIds(plan), planService.planCardReviewIds(plan), gradedCards);
        }
        if (hit == null) {
            hit = nextInPool("projectQuestion", planService.planProjectQuestionIds(plan),
                    planService.planProjectQuestionReviewIds(plan), gradedQuestions);
        }
        if (hit == null) {
            hit = nextInPool("projectCard", planService.planProjectCardIds(plan),
                    planService.planProjectCardReviewIds(plan), gradedCards);
        }
        if (hit == null) {
            return null;
        }
        if ("card".equals(hit.getPool()) || "projectCard".equals(hit.getPool())) {
            Card card = cardMapper.selectById(hit.getId());
            hit.setTitle(card == null ? "" : card.getFront());
        } else {
            InterviewQuestion question = questionMapper.selectById(hit.getId());
            hit.setTitle(question == null ? "" : question.getTitle());
        }
        return hit;
    }

    /** 浏览页分类下拉的全量选项（不受当前筛选影响） */
    public List<String> categories(Integer type) {
        Set<String> set = new TreeSet<>();
        for (InterviewQuestion question : questionMapper.selectList(Wrappers.<InterviewQuestion>lambdaQuery()
                .eq(InterviewQuestion::getStatus, 1)
                .eq(type != null, InterviewQuestion::getQType, type)
                .select(InterviewQuestion::getCategory))) {
            if (notBlank(question.getCategory())) {
                set.add(question.getCategory().trim());
            }
        }
        return new ArrayList<>(set);
    }

    public Object gradeCard(Long userId, Long cardId, Integer grade, boolean slim) {
        Vo.Plan plan = gradeCard(userId, cardId, grade);
        return slim ? gradeResult(userId, plan) : plan;
    }

    public Object gradeQuestion(Long userId, Long questionId, Integer grade, boolean slim) {
        Vo.Plan plan = gradeQuestion(userId, questionId, grade);
        return slim ? gradeResult(userId, plan) : plan;
    }

    /** 用户端修改答案：直接覆盖原答案，不留历史；只能改本人可见的启用内容 */
    public void fixAnswer(Long userId, Req.AnswerFix req) {
        if (req.getCardId() != null) {
            Card card = cardMapper.selectById(req.getCardId());
            if (card == null || card.getStatus() != 1
                    || (card.getUserId() != null && !card.getUserId().equals(userId))) {
                throw new BizException(404, "卡片不存在");
            }
            if (nz(card.getCardType()) == Card.TYPE_PROJECT) {
                card.setProjBackground(trim(req.getProjBackground()));
                card.setProjDuty(trim(req.getProjDuty()));
                card.setProjSolution(trim(req.getProjSolution()));
                card.setProjTradeoff(trim(req.getProjTradeoff()));
                card.setProjResult(trim(req.getProjResult()));
            } else {
                if (!notBlank(req.getBack())) {
                    throw new BizException("答案不能为空");
                }
                card.setBack(req.getBack().trim());
            }
            card.setUpdatedBy(userId);
            cardMapper.updateById(card);
            return;
        }
        if (req.getQuestionId() != null) {
            InterviewQuestion question = questionMapper.selectById(req.getQuestionId());
            if (question == null || question.getStatus() != 1) {
                throw new BizException(404, "题目不存在");
            }
            if (!notBlank(req.getAnswer())) {
                throw new BizException("答案不能为空");
            }
            question.setAnswer(req.getAnswer().trim());
            question.setUpdatedBy(userId);
            questionMapper.updateById(question);
            return;
        }
        throw new BizException("缺少要修改的内容");
    }

    private String trim(String text) {
        return text == null ? null : text.trim();
    }

    private Vo.GradeResult gradeResult(Long userId, Vo.Plan plan) {
        Vo.GradeResult result = new Vo.GradeResult();
        result.setCardStat(plan.getCardStat());
        result.setQuestionStat(plan.getQuestionStat());
        result.setProjectCardStat(plan.getProjectCardStat());
        result.setProjectQuestionStat(plan.getProjectQuestionStat());
        result.setCheckinStatus(checkinService.statusOf(userId, plan.getBizDate()));
        result.setStudyDone(nz(plan.getCardDone()) + nz(plan.getQuestionDone())
                + nz(plan.getProjectCardDone()) + nz(plan.getProjectQuestionDone()));
        result.setStudyTotal(nz(plan.getCardTotal()) + nz(plan.getQuestionTotal())
                + nz(plan.getProjectCardTotal()) + nz(plan.getProjectQuestionTotal()));
        return result;
    }

    private boolean matchPool(String pool, String key) {
        return !notBlank(pool) || pool.equals(key);
    }

    private void appendQuestionPool(List<Vo.QueueItem> reviews, List<Vo.QueueItem> news, List<Vo.QueueItem> extras,
                                    String pool, List<Vo.PlanQuestion> rows) {
        for (Vo.PlanQuestion row : rows) {
            Vo.QueueItem item = new Vo.QueueItem();
            item.setPool(pool);
            item.setQuestion(row);
            item.setRequired(row.getRequired());
            if (row.getReview() != null && row.getReview() == 1) {
                item.setKind("review");
                reviews.add(item);
            } else if (row.getRequired() != null && row.getRequired() == 1) {
                item.setKind("new");
                news.add(item);
            } else {
                item.setKind("extra");
                extras.add(item);
            }
        }
    }

    private void appendCardPool(List<Vo.QueueItem> reviews, List<Vo.QueueItem> news, List<Vo.QueueItem> extras,
                                String pool, List<Vo.PlanCard> rows) {
        for (Vo.PlanCard row : rows) {
            Vo.QueueItem item = new Vo.QueueItem();
            item.setPool(pool);
            item.setCard(row);
            item.setRequired(row.getRequired());
            if (row.getReview() != null && row.getReview() == 1) {
                item.setKind("review");
                reviews.add(item);
            } else if (row.getRequired() != null && row.getRequired() == 1) {
                item.setKind("new");
                news.add(item);
            } else {
                item.setKind("extra");
                extras.add(item);
            }
        }
    }

    /** 复习位全须清；新学位按计划序前 newNeed 个为打卡必做，其余可选加练 */
    private void markRequired(List<Vo.PlanCard> rows, Vo.PoolStat stat) {
        int seen = 0;
        for (Vo.PlanCard row : rows) {
            if (row.getReview() != null && row.getReview() == 1) {
                row.setRequired(1);
            } else {
                row.setRequired(seen < stat.getNewNeed() ? 1 : 0);
                seen++;
            }
        }
    }

    private void markQuestionRequired(List<Vo.PlanQuestion> rows, Vo.PoolStat stat) {
        int seen = 0;
        for (Vo.PlanQuestion row : rows) {
            if (row.getReview() != null && row.getReview() == 1) {
                row.setRequired(1);
            } else {
                row.setRequired(seen < stat.getNewNeed() ? 1 : 0);
                seen++;
            }
        }
    }

    private Vo.NextItem nextInPool(String pool, List<Long> planIds, List<Long> reviewIds, Set<Long> graded) {
        Set<Long> reviews = new HashSet<>(reviewIds);
        for (Long id : reviewIds) {
            if (!graded.contains(id)) {
                return nextHit(pool, "review", id);
            }
        }
        List<Long> fresh = new ArrayList<>();
        for (Long id : planIds) {
            if (!reviews.contains(id)) {
                fresh.add(id);
            }
        }
        int need = (int) Math.ceil(fresh.size() * CheckinService.NEW_PASS_PERCENT / 100.0);
        for (int i = 0; i < need && i < fresh.size(); i++) {
            if (!graded.contains(fresh.get(i))) {
                return nextHit(pool, "new", fresh.get(i));
            }
        }
        return null;
    }

    private Vo.NextItem nextHit(String pool, String kind, Long id) {
        Vo.NextItem item = new Vo.NextItem();
        item.setPool(pool);
        item.setKind(kind);
        item.setId(id);
        return item;
    }

    private Map<Long, CardReview> latestReviews(Long userId, List<Long> cardIds) {
        Map<Long, CardReview> latest = new HashMap<>();
        if (cardIds.isEmpty()) {
            return latest;
        }
        for (CardReview review : reviewMapper.selectList(Wrappers.<CardReview>lambdaQuery()
                .eq(CardReview::getUserId, userId)
                .in(CardReview::getCardId, cardIds)
                .orderByAsc(CardReview::getId))) {
            latest.put(review.getCardId(), review);
        }
        return latest;
    }

    public Vo.Plan gradeCard(Long userId, Long cardId, Integer grade) {
        if (grade == null || grade < GRADE_FORGOT || grade > GRADE_REMEMBERED) {
            throw new BizException("自评结果不合法");
        }
        Card card = cardMapper.selectById(cardId);
        if (card == null || card.getStatus() != 1) {
            throw new BizException(404, "卡片不存在");
        }
        LocalDate bizDate = dayService.bizDate(settingService.resetHour(userId));
        boolean firstToday = !planService.gradedCardIds(userId, bizDate).contains(cardId);

        CardReview latest = reviewMapper.selectLatest(userId, cardId);
        int prevInterval = latest == null ? 0 : nz(latest.getIntervalDays());
        int prevRound = latest == null ? 0 : nz(latest.getRound());
        int interval;
        int round;
        LocalDate due;
        if (grade == GRADE_REMEMBERED) {
            interval = prevInterval <= 0 ? 1 : Math.min(prevInterval * 2, MAX_INTERVAL);
            round = prevRound + 1;
            due = bizDate.plusDays(interval);
        } else if (grade == GRADE_VAGUE) {
            interval = Math.max(1, prevInterval);
            round = prevRound;
            due = bizDate.plusDays(1);
        } else {
            interval = 1;
            round = 1;
            due = bizDate.plusDays(1);
        }

        CardReview sameDay = reviewMapper.selectOne(Wrappers.<CardReview>lambdaQuery()
                .eq(CardReview::getUserId, userId)
                .eq(CardReview::getCardId, cardId)
                .eq(CardReview::getBizDate, bizDate));
        if (sameDay == null) {
            sameDay = new CardReview();
            sameDay.setUserId(userId);
            sameDay.setCardId(cardId);
            sameDay.setBizDate(bizDate);
            sameDay.setRound(Math.max(1, round));
        }
        sameDay.setGrade(grade);
        sameDay.setIntervalDays(interval);
        sameDay.setDueDate(due);
        sameDay.setReviewedAt(LocalDateTime.now());
        if (sameDay.getId() == null) {
            reviewMapper.insert(sameDay);
        } else {
            reviewMapper.updateById(sameDay);
        }

        DailyStudyPlan plan = planService.find(userId, bizDate);
        if (firstToday && plan != null) {
            if (planService.planCardIds(plan).contains(cardId)) {
                planService.markCardDone(plan.getId());
            } else if (planService.planProjectCardIds(plan).contains(cardId)) {
                planService.markProjectCardDone(plan.getId());
            }
        }
        checkinService.recompute(userId, bizDate);
        return plan(userId);
    }

    public Vo.Plan gradeQuestion(Long userId, Long questionId, Integer grade) {
        if (grade == null || grade < GRADE_FORGOT || grade > GRADE_REMEMBERED) {
            throw new BizException("自评结果不合法");
        }
        InterviewQuestion question = questionMapper.selectById(questionId);
        if (question == null || question.getStatus() != 1) {
            throw new BizException(404, "题目不存在");
        }
        LocalDate bizDate = dayService.bizDate(settingService.resetHour(userId));
        boolean firstToday = !planService.gradedQuestionIds(userId, bizDate).contains(questionId);

        QuestionLog log = questionLogMapper.selectOne(Wrappers.<QuestionLog>lambdaQuery()
                .eq(QuestionLog::getUserId, userId)
                .eq(QuestionLog::getQuestionId, questionId)
                .eq(QuestionLog::getBizDate, bizDate));
        if (log == null) {
            log = new QuestionLog();
            log.setUserId(userId);
            log.setQuestionId(questionId);
            log.setBizDate(bizDate);
            log.setGrade(grade);
            log.setReviewedAt(LocalDateTime.now());
            questionLogMapper.insert(log);
        } else {
            log.setGrade(grade);
            log.setReviewedAt(LocalDateTime.now());
            questionLogMapper.updateById(log);
        }

        DailyStudyPlan plan = planService.find(userId, bizDate);
        if (firstToday && plan != null) {
            if (planService.planQuestionIds(plan).contains(questionId)) {
                planService.markQuestionDone(plan.getId());
            } else if (planService.planProjectQuestionIds(plan).contains(questionId)) {
                planService.markProjectQuestionDone(plan.getId());
            }
        }
        checkinService.recompute(userId, bizDate);
        return plan(userId);
    }

    /** 卡片浏览：按卡组列出，带最近复习状态；type 为空表示全部类型；分页返回 */
    public Vo.Page<Vo.PlanCard> cards(Long userId, Long groupId, String kw, Integer type, Integer page, Integer size) {
        Set<Long> reviewedToday = planService.gradedCardIds(userId, dayService.bizDate(settingService.resetHour(userId)));
        Map<Long, CardGroup> groups = groupNameMap();
        int pageSize = pageSize(size);
        int offset = (pageNo(page) - 1) * pageSize;
        List<Card> list = cardMapper.selectList(visibleCardQuery(groupId, kw, userId, type)
                .orderByAsc(Card::getGroupId)
                .orderByAsc(Card::getId)
                .last("LIMIT " + pageSize + " OFFSET " + offset));
        List<Long> ids = new ArrayList<>();
        for (Card card : list) {
            ids.add(card.getId());
        }
        Map<Long, CardReview> latest = latestReviews(userId, ids);
        List<Vo.PlanCard> rows = new ArrayList<>();
        for (Card card : list) {
            rows.add(cardRow(card, groups, reviewedToday, Collections.emptySet(), latest.get(card.getId())));
        }
        Vo.Page<Vo.PlanCard> result = new Vo.Page<>();
        result.setRows(rows);
        result.setTotal(cardMapper.selectCount(visibleCardQuery(groupId, kw, userId, type)).intValue());
        return result;
    }

    public List<Vo.GroupRow> groups(Long userId) {
        List<Vo.GroupRow> rows = new ArrayList<>();
        for (CardGroup group : groupMapper.selectList(Wrappers.<CardGroup>lambdaQuery()
                .eq(CardGroup::getStatus, 1)
                .and(w -> w.isNull(CardGroup::getUserId).or().eq(CardGroup::getUserId, userId))
                .orderByAsc(CardGroup::getId))) {
            long count = cardMapper.selectCount(Wrappers.<Card>lambdaQuery()
                    .eq(Card::getGroupId, group.getId())
                    .eq(Card::getStatus, 1));
            Vo.GroupRow row = new Vo.GroupRow();
            row.setId(group.getId());
            row.setDirection(group.getDirection());
            row.setName(group.getName());
            row.setDescription(group.getDescription());
            row.setStatus(group.getStatus());
            row.setCardCount((int) count);
            rows.add(row);
        }
        return rows;
    }

    /** 题目浏览；type 为空表示全部类型；分页返回 */
    public Vo.Page<Vo.PlanQuestion> questions(Long userId, String direction, String category, String kw, Integer type,
                                              Integer page, Integer size) {
        Set<Long> answeredToday = planService.gradedQuestionIds(userId, dayService.bizDate(settingService.resetHour(userId)));
        int pageSize = pageSize(size);
        int offset = (pageNo(page) - 1) * pageSize;
        List<InterviewQuestion> list = questionMapper.selectList(questionQuery(direction, category, kw, type)
                .orderByAsc(InterviewQuestion::getId)
                .last("LIMIT " + pageSize + " OFFSET " + offset));
        List<Vo.PlanQuestion> rows = new ArrayList<>();
        for (InterviewQuestion question : list) {
            rows.add(questionRow(question, answeredToday, Collections.emptySet()));
        }
        Vo.Page<Vo.PlanQuestion> result = new Vo.Page<>();
        result.setRows(rows);
        result.setTotal(questionMapper.selectCount(questionQuery(direction, category, kw, type)).intValue());
        return result;
    }

    private LambdaQueryWrapper<InterviewQuestion> questionQuery(String direction, String category, String kw, Integer type) {
        return Wrappers.<InterviewQuestion>lambdaQuery()
                .eq(InterviewQuestion::getStatus, 1)
                .eq(type != null, InterviewQuestion::getQType, type)
                .eq(notBlank(direction), InterviewQuestion::getDirection, direction)
                .eq(notBlank(category), InterviewQuestion::getCategory, category)
                .like(notBlank(kw), InterviewQuestion::getTitle, kw);
    }

    private int pageSize(Integer size) {
        if (size == null || size <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private int pageNo(Integer page) {
        return page == null || page <= 0 ? 1 : page;
    }

    private Vo.PlanCard cardRow(Card card, Map<Long, CardGroup> groups, Set<Long> reviewedToday, Set<Long> reviewIds,
                                CardReview latest) {
        Vo.PlanCard row = new Vo.PlanCard();
        row.setCardId(card.getId());
        row.setGroupId(card.getGroupId());
        CardGroup group = groups.get(card.getGroupId());
        row.setGroupName(group == null ? "未分组" : group.getName());
        row.setDirection(group == null ? null : group.getDirection());
        row.setCardType(nz(card.getCardType()));
        row.setFront(card.getFront());
        row.setBack(card.getBack());
        row.setProjBackground(card.getProjBackground());
        row.setProjDuty(card.getProjDuty());
        row.setProjSolution(card.getProjSolution());
        row.setProjTradeoff(card.getProjTradeoff());
        row.setProjResult(card.getProjResult());
        row.setTags(card.getTags());
        row.setRound(latest == null ? 0 : nz(latest.getRound()));
        boolean gradedNow = reviewedToday.contains(card.getId());
        boolean reviewSlot = reviewIds.contains(card.getId());
        row.setGraded(gradedNow ? 1 : 0);
        row.setReview(reviewSlot ? 1 : 0);
        if (gradedNow) {
            row.setKind("done");
        } else if (reviewSlot || latest != null) {
            row.setKind("review");
        } else {
            row.setKind("new");
        }
        return row;
    }

    private Vo.PlanQuestion questionRow(InterviewQuestion question, Set<Long> answeredToday, Set<Long> reviewIds) {
        Vo.PlanQuestion row = new Vo.PlanQuestion();
        row.setQuestionId(question.getId());
        row.setDirection(question.getDirection());
        row.setQType(nz(question.getQType()));
        row.setCategory(question.getCategory());
        row.setDifficulty(question.getDifficulty());
        row.setTitle(question.getTitle());
        row.setAnswer(question.getAnswer());
        row.setFollowups(question.getFollowups());
        row.setPitfalls(question.getPitfalls());
        boolean graded = answeredToday.contains(question.getId());
        boolean reviewSlot = reviewIds.contains(question.getId());
        row.setGraded(graded ? 1 : 0);
        row.setReview(reviewSlot ? 1 : 0);
        row.setKind(graded ? "done" : reviewSlot ? "review" : "new");
        return row;
    }

    /** selectBatchIds 不保证顺序，按计划的 ids 序回填，保住「复习优先 → 分类轮转」 */
    private List<Card> cardsByIds(List<Long> ids) {
        List<Card> rows = new ArrayList<>();
        if (ids.isEmpty()) {
            return rows;
        }
        Map<Long, Card> map = new HashMap<>();
        for (Card card : cardMapper.selectBatchIds(ids)) {
            map.put(card.getId(), card);
        }
        for (Long id : ids) {
            Card card = map.get(id);
            if (card != null) {
                rows.add(card);
            }
        }
        return rows;
    }

    private List<InterviewQuestion> questionsByIds(List<Long> ids) {
        List<InterviewQuestion> rows = new ArrayList<>();
        if (ids.isEmpty()) {
            return rows;
        }
        Map<Long, InterviewQuestion> map = new HashMap<>();
        for (InterviewQuestion question : questionMapper.selectBatchIds(ids)) {
            map.put(question.getId(), question);
        }
        for (Long id : ids) {
            InterviewQuestion question = map.get(id);
            if (question != null) {
                rows.add(question);
            }
        }
        return rows;
    }

    private long countCards(Long userId, int cardType) {
        return cardMapper.selectCount(Wrappers.<Card>lambdaQuery()
                .eq(Card::getStatus, 1)
                .eq(Card::getCardType, cardType)
                .and(w -> w.isNull(Card::getUserId).or().eq(Card::getUserId, userId)));
    }

    /** 仅过滤条件；排序由列表查询自行追加（H2 的 COUNT 不允许 ORDER BY 非聚合列） */
    private LambdaQueryWrapper<Card> visibleCardQuery(Long groupId, String kw, Long userId, Integer type) {
        return Wrappers.<Card>lambdaQuery()
                .eq(Card::getStatus, 1)
                .eq(type != null, Card::getCardType, type)
                .eq(groupId != null, Card::getGroupId, groupId)
                .and(w -> w.isNull(Card::getUserId).or().eq(Card::getUserId, userId))
                .and(notBlank(kw), w -> w.like(Card::getFront, kw).or().like(Card::getTags, kw));
    }

    private Map<Long, CardGroup> groupNameMap() {
        Map<Long, CardGroup> map = new HashMap<>();
        for (CardGroup group : groupMapper.selectList(null)) {
            map.put(group.getId(), group);
        }
        return map;
    }

    private boolean notBlank(String text) {
        return text != null && !text.trim().isEmpty();
    }

    private int nz(Integer value) {
        return value == null ? 0 : value;
    }

    private int nz(Integer value, int fallback) {
        return value == null ? fallback : value;
    }
}
