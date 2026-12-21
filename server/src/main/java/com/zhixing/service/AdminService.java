package com.zhixing.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zhixing.common.BizException;
import com.zhixing.dto.Req;
import com.zhixing.dto.Vo;
import com.zhixing.entity.Card;
import com.zhixing.entity.CardGroup;
import com.zhixing.entity.CheckinRecord;
import com.zhixing.entity.HabitItem;
import com.zhixing.entity.InterviewQuestion;
import com.zhixing.entity.ScheduleTemplate;
import com.zhixing.entity.User;
import com.zhixing.mapper.CardGroupMapper;
import com.zhixing.mapper.CardMapper;
import com.zhixing.mapper.CardReviewMapper;
import com.zhixing.mapper.CheckinRecordMapper;
import com.zhixing.mapper.HabitItemMapper;
import com.zhixing.mapper.InterviewQuestionMapper;
import com.zhixing.mapper.ScheduleTemplateMapper;
import com.zhixing.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 管理端：题库、知识库、用户、默认时间安排模版 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminService {

    private final InterviewQuestionMapper questionMapper;
    private final CardGroupMapper groupMapper;
    private final CardMapper cardMapper;
    private final UserMapper userMapper;
    private final CheckinRecordMapper checkinMapper;
    private final HabitItemMapper habitMapper;
    private final ScheduleTemplateMapper templateMapper;
    private final CardReviewMapper reviewMapper;
    private final SettingService settingService;
    private final AuthService authService;
    private final CheckinService checkinService;
    private final DayService dayService;

    // ---------------- 题库 ----------------

    public List<InterviewQuestion> questions(String direction, String category, String status, String kw, Integer type) {
        Integer st = status == null || status.isEmpty() ? null : Integer.valueOf(status);
        return questionMapper.selectList(Wrappers.<InterviewQuestion>lambdaQuery()
                .eq(type != null, InterviewQuestion::getQType, type)
                .eq(notBlank(direction), InterviewQuestion::getDirection, direction)
                .eq(notBlank(category), InterviewQuestion::getCategory, category)
                .eq(st != null, InterviewQuestion::getStatus, st)
                .like(notBlank(kw), InterviewQuestion::getTitle, kw)
                .orderByDesc(InterviewQuestion::getId));
    }

    public InterviewQuestion saveQuestion(Long adminId, Long id, Req.QuestionSave req) {
        if (req.getTitle() == null || req.getTitle().trim().isEmpty()) {
            throw new BizException("题目标题不能为空");
        }
        if (req.getDirection() == null || req.getDirection().trim().isEmpty()) {
            throw new BizException("方向不能为空");
        }
        InterviewQuestion question = id == null ? new InterviewQuestion() : questionMapper.selectById(id);
        if (question == null) {
            throw new BizException(404, "题目不存在");
        }
        question.setDirection(req.getDirection().trim());
        question.setCategory(trim(req.getCategory()));
        question.setSubCategory(trim(req.getSubCategory()));
        question.setTitle(req.getTitle().trim());
        question.setAnswer(req.getAnswer());
        question.setFollowups(req.getFollowups());
        question.setPitfalls(req.getPitfalls());
        question.setDifficulty(notBlank(req.getDifficulty()) ? req.getDifficulty().trim() : "基础");
        if (req.getQType() != null) {
            question.setQType(req.getQType() == 1 ? 1 : 0);
        }
        question.setUpdatedBy(adminId);
        question.setUpdatedAt(LocalDateTime.now());
        if (id == null) {
            if (question.getQType() == null) {
                question.setQType(InterviewQuestion.TYPE_INTERVIEW);
            }
            question.setStatus(1);
            question.setCreatedAt(LocalDateTime.now());
            questionMapper.insert(question);
        } else {
            questionMapper.updateById(question);
        }
        return question;
    }

    public void setQuestionStatus(Long id, Integer status) {
        InterviewQuestion question = questionMapper.selectById(id);
        if (question == null) {
            throw new BizException(404, "题目不存在");
        }
        question.setStatus(status != null && status == 1 ? 1 : 0);
        question.setUpdatedAt(LocalDateTime.now());
        questionMapper.updateById(question);
    }

    public void deleteQuestion(Long id) {
        if (questionMapper.deleteById(id) == 0) {
            throw new BizException(404, "题目不存在");
        }
    }

    public Vo.ImportResult importQuestions(Req.QuestionImport req) {
        int total = req.getItems() == null ? 0 : req.getItems().size();
        boolean dryRun = Boolean.TRUE.equals(req.getDryRun());
        int qType = req.getQType() != null && req.getQType() == 1
                ? InterviewQuestion.TYPE_SCENARIO : InterviewQuestion.TYPE_INTERVIEW;
        List<Map<String, Object>> fails = new ArrayList<>();
        Set<String> existing = new HashSet<>();
        for (InterviewQuestion question : questionMapper.selectList(Wrappers.<InterviewQuestion>lambdaQuery()
                .select(InterviewQuestion::getTitle))) {
            existing.add(normalize(question.getTitle()));
        }
        Set<String> batch = new LinkedHashSet<>();
        int success = 0;
        for (int i = 0; i < total; i++) {
            Req.QuestionSave item = req.getItems().get(i);
            int rowNo = i + 1;
            if (item.getTitle() == null || item.getTitle().trim().isEmpty()) {
                fails.add(failRow(rowNo, "标题为空"));
                continue;
            }
            if (item.getDirection() == null || item.getDirection().trim().isEmpty()) {
                fails.add(failRow(rowNo, "方向为空"));
                continue;
            }
            String key = normalize(item.getTitle());
            if (existing.contains(key) || batch.contains(key)) {
                fails.add(failRow(rowNo, "标题重复"));
                continue;
            }
            batch.add(key);
            if (!dryRun) {
                if (item.getQType() == null) {
                    item.setQType(qType);
                }
                saveQuestionInternal(null, item);
            }
            success++;
        }
        Vo.ImportResult result = new Vo.ImportResult();
        result.setTotal(total);
        result.setSuccess(success);
        result.setFail(fails.size());
        result.setFails(fails);
        log.info("questions imported total={} success={} fail={} dryRun={}", total, success, fails.size(), dryRun);
        return result;
    }

    private void saveQuestionInternal(Long adminId, Req.QuestionSave req) {
        InterviewQuestion question = new InterviewQuestion();
        question.setDirection(req.getDirection().trim());
        question.setCategory(trim(req.getCategory()));
        question.setSubCategory(trim(req.getSubCategory()));
        question.setTitle(req.getTitle().trim());
        question.setAnswer(req.getAnswer());
        question.setFollowups(req.getFollowups());
        question.setPitfalls(req.getPitfalls());
        question.setDifficulty(notBlank(req.getDifficulty()) ? req.getDifficulty().trim() : "基础");
        question.setQType(req.getQType() != null && req.getQType() == 1
                ? InterviewQuestion.TYPE_SCENARIO : InterviewQuestion.TYPE_INTERVIEW);
        question.setStatus(1);
        question.setUpdatedBy(adminId);
        question.setCreatedAt(LocalDateTime.now());
        question.setUpdatedAt(LocalDateTime.now());
        questionMapper.insert(question);
    }

    // ---------------- 知识库 ----------------

    public List<Vo.GroupRow> groups(String direction, String status, Integer type) {
        Integer st = status == null || status.isEmpty() ? null : Integer.valueOf(status);
        List<Vo.GroupRow> rows = new ArrayList<>();
        for (CardGroup group : groupMapper.selectList(Wrappers.<CardGroup>lambdaQuery()
                .isNull(CardGroup::getUserId)
                .eq(st != null, CardGroup::getStatus, st)
                .eq(notBlank(direction), CardGroup::getDirection, direction)
                .orderByAsc(CardGroup::getId))) {
            long count = cardMapper.selectCount(Wrappers.<Card>lambdaQuery()
                    .eq(Card::getGroupId, group.getId())
                    .eq(type != null, Card::getCardType, type));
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

    public CardGroup saveGroup(Long adminId, Long id, Req.GroupSave req) {
        if (req.getName() == null || req.getName().trim().isEmpty()) {
            throw new BizException("卡组名称不能为空");
        }
        CardGroup group = id == null ? new CardGroup() : groupMapper.selectById(id);
        if (group == null) {
            throw new BizException(404, "卡组不存在");
        }
        group.setDirection(trim(req.getDirection()));
        group.setName(req.getName().trim());
        group.setDescription(trim(req.getDescription()));
        group.setUpdatedBy(adminId);
        if (id == null) {
            group.setUserId(null);
            group.setStatus(1);
            group.setCreatedAt(LocalDateTime.now());
            groupMapper.insert(group);
        } else {
            groupMapper.updateById(group);
        }
        return group;
    }

    public void setGroupStatus(Long id, Integer status) {
        CardGroup group = groupMapper.selectById(id);
        if (group == null) {
            throw new BizException(404, "卡组不存在");
        }
        group.setStatus(status != null && status == 1 ? 1 : 0);
        groupMapper.updateById(group);
    }

    public void deleteGroup(Long id) {
        long count = cardMapper.selectCount(Wrappers.<Card>lambdaQuery().eq(Card::getGroupId, id));
        if (count > 0) {
            throw new BizException("卡组下仍有知识卡，请先移除或转移");
        }
        if (groupMapper.deleteById(id) == 0) {
            throw new BizException(404, "卡组不存在");
        }
    }

    public List<Card> cards(Long groupId, String status, String kw, Integer type) {
        Integer st = status == null || status.isEmpty() ? null : Integer.valueOf(status);
        return cardMapper.selectList(Wrappers.<Card>lambdaQuery()
                .isNull(Card::getUserId)
                .eq(type != null, Card::getCardType, type)
                .eq(groupId != null, Card::getGroupId, groupId)
                .eq(st != null, Card::getStatus, st)
                .and(notBlank(kw), w -> w.like(Card::getFront, kw).or().like(Card::getTags, kw))
                .orderByAsc(Card::getGroupId)
                .orderByDesc(Card::getId));
    }

    public Card saveCard(Long adminId, Long id, Req.CardSave req) {
        if (req.getGroupId() == null || groupMapper.selectById(req.getGroupId()) == null) {
            throw new BizException("请先选择所属卡组");
        }
        if (req.getFront() == null || req.getFront().trim().isEmpty()) {
            throw new BizException("卡片正面不能为空");
        }
        Card card = id == null ? new Card() : cardMapper.selectById(id);
        if (card == null) {
            throw new BizException(404, "卡片不存在");
        }
        card.setGroupId(req.getGroupId());
        card.setFront(req.getFront().trim());
        card.setBack(req.getBack());
        card.setProjBackground(trim(req.getProjBackground()));
        card.setProjDuty(trim(req.getProjDuty()));
        card.setProjSolution(trim(req.getProjSolution()));
        card.setProjTradeoff(trim(req.getProjTradeoff()));
        card.setProjResult(trim(req.getProjResult()));
        card.setTags(trim(req.getTags()));
        if (req.getCardType() != null) {
            card.setCardType(req.getCardType() == 1 ? 1 : 0);
        }
        // 同表换大类时保全内容：记忆卡→项目卡把背面放进「方案」，反向把五段拼回背面
        if (id != null && req.getCardType() != null) {
            if (card.getCardType() == Card.TYPE_PROJECT && !notBlank(card.getProjSolution()) && notBlank(card.getBack())) {
                card.setProjSolution(card.getBack().trim());
            } else if (card.getCardType() == Card.TYPE_MEMORY && !notBlank(card.getBack())) {
                String joined = joinSegments(card.getProjBackground(), card.getProjDuty(), card.getProjSolution(),
                        card.getProjTradeoff(), card.getProjResult());
                if (notBlank(joined)) {
                    card.setBack(joined);
                }
            }
        }
        card.setUpdatedBy(adminId);
        if (id == null) {
            if (card.getCardType() == null) {
                card.setCardType(Card.TYPE_MEMORY);
            }
            card.setUserId(null);
            card.setStatus(1);
            card.setCreatedAt(LocalDateTime.now());
            cardMapper.insert(card);
        } else {
            cardMapper.updateById(card);
        }
        return card;
    }

    public void setCardStatus(Long id, Integer status) {
        Card card = cardMapper.selectById(id);
        if (card == null) {
            throw new BizException(404, "知识卡不存在");
        }
        card.setStatus(status != null && status == 1 ? 1 : 0);
        cardMapper.updateById(card);
    }

    public void deleteCard(Long id) {
        if (cardMapper.deleteById(id) == 0) {
            throw new BizException(404, "知识卡不存在");
        }
    }

    // ---------------- 大类转换 ----------------

    private static final List<String> KINDS = Arrays.asList("question", "scenario", "card", "projectCard");

    /**
     * 编辑时更换大类（题目 ↔ 卡片跨表）：按字段映射在目标表新建、删除源记录。
     * 题目→卡片：题干→正面，答案→背面（项目卡放「方案」），追问/踩坑随答案保留，分类→卡组（不存在则建）。
     * 卡片→题目：正面→题干，背面/五段→答案，卡组名→分类。
     */
    @Transactional
    public Object convert(Long adminId, Req.Convert req) {
        String sourceKind = req.getSourceKind();
        String targetKind = req.getTargetKind();
        if (!KINDS.contains(sourceKind) || !KINDS.contains(targetKind)) {
            throw new BizException("未知大类");
        }
        boolean sourceIsQuestion = "question".equals(sourceKind) || "scenario".equals(sourceKind);
        boolean targetIsQuestion = "question".equals(targetKind) || "scenario".equals(targetKind);
        if (sourceIsQuestion == targetIsQuestion) {
            throw new BizException("同表大类请直接保存");
        }
        if (req.getSourceId() == null) {
            throw new BizException("缺少源记录");
        }
        if (sourceIsQuestion) {
            InterviewQuestion source = questionMapper.selectById(req.getSourceId());
            if (source == null) {
                throw new BizException(404, "题目不存在");
            }
            Req.QuestionSave form = req.getQuestion();
            if (form == null || form.getTitle() == null || form.getTitle().trim().isEmpty()) {
                throw new BizException("题干不能为空");
            }
            Req.CardSave cs = new Req.CardSave();
            cs.setFront(form.getTitle().trim());
            cs.setCardType("projectCard".equals(targetKind) ? Card.TYPE_PROJECT : Card.TYPE_MEMORY);
            cs.setGroupId(resolveGroup(form.getCategory(), form.getDirection(), adminId));
            String followups = labeled("常见追问", form.getFollowups());
            String pitfalls = labeled("踩坑点", form.getPitfalls());
            String extra = notBlank(followups) && notBlank(pitfalls) ? followups + "\n\n" + pitfalls : followups + pitfalls;
            String answer = notBlank(extra)
                    ? (notBlank(form.getAnswer()) ? form.getAnswer().trim() + "\n\n" + extra : extra)
                    : form.getAnswer();
            if ("projectCard".equals(targetKind)) {
                cs.setProjSolution(answer);
            } else {
                cs.setBack(answer);
            }
            Card saved = saveCard(adminId, null, cs);
            questionMapper.deleteById(req.getSourceId());
            log.info("question {} converted to {} as card {}", req.getSourceId(), targetKind, saved.getId());
            return saved;
        }
        Card source = cardMapper.selectById(req.getSourceId());
        if (source == null) {
            throw new BizException(404, "卡片不存在");
        }
        Req.CardSave form = req.getCard();
        if (form == null || form.getFront() == null || form.getFront().trim().isEmpty()) {
            throw new BizException("卡片正面不能为空");
        }
        Long groupId = form.getGroupId() != null ? form.getGroupId() : source.getGroupId();
        CardGroup group = groupId == null ? null : groupMapper.selectById(groupId);
        Req.QuestionSave qs = new Req.QuestionSave();
        qs.setTitle(form.getFront().trim());
        qs.setAnswer("projectCard".equals(sourceKind)
                ? joinSegments(form.getProjBackground(), form.getProjDuty(), form.getProjSolution(),
                        form.getProjTradeoff(), form.getProjResult())
                : form.getBack());
        qs.setCategory(group == null ? "" : group.getName());
        qs.setDirection(group != null && notBlank(group.getDirection()) ? group.getDirection() : "Java");
        qs.setQType("scenario".equals(targetKind) ? InterviewQuestion.TYPE_SCENARIO : InterviewQuestion.TYPE_INTERVIEW);
        qs.setDifficulty("scenario".equals(targetKind) ? "开放" : "基础");
        InterviewQuestion saved = saveQuestion(adminId, null, qs);
        cardMapper.deleteById(req.getSourceId());
        log.info("card {} converted to {} as question {}", req.getSourceId(), targetKind, saved.getId());
        return saved;
    }

    /** 按分类名找系统卡组，没有则新建，供题目转卡片落组 */
    private Long resolveGroup(String category, String direction, Long adminId) {
        String name = notBlank(category) ? category.trim() : "其他";
        CardGroup group = groupMapper.selectOne(Wrappers.<CardGroup>lambdaQuery()
                .isNull(CardGroup::getUserId)
                .eq(CardGroup::getName, name)
                .last("LIMIT 1"));
        if (group == null) {
            Req.GroupSave gs = new Req.GroupSave();
            gs.setName(name);
            gs.setDirection(notBlank(direction) ? direction.trim() : "Java");
            group = saveGroup(adminId, null, gs);
        }
        return group.getId();
    }

    private String labeled(String label, String text) {
        return notBlank(text) ? "【" + label + "】\n" + text.trim() : "";
    }

    private String joinSegments(String background, String duty, String solution, String tradeoff, String result) {
        StringBuilder sb = new StringBuilder();
        String[][] segments = {
                {"背景", background}, {"我的职责", duty}, {"方案", solution}, {"难点与取舍", tradeoff}, {"结果", result}
        };
        for (String[] segment : segments) {
            if (notBlank(segment[1])) {
                if (sb.length() > 0) {
                    sb.append("\n\n");
                }
                sb.append("【").append(segment[0]).append("】\n").append(segment[1].trim());
            }
        }
        return sb.toString();
    }

    @Transactional
    public Vo.ImportResult importCards(Req.CardImport req) {
        CardGroup group = req.getGroupId() == null ? null : groupMapper.selectById(req.getGroupId());
        if (group == null) {
            throw new BizException("请先选择导入的目标卡组");
        }
        int cardType = req.getCardType() != null && req.getCardType() == 1
                ? Card.TYPE_PROJECT : Card.TYPE_MEMORY;
        Vo.ImportResult result = new Vo.ImportResult();
        List<Map<String, Object>> fails = new ArrayList<>();
        int success = 0;
        int total = req.getItems() == null ? 0 : req.getItems().size();
        boolean dryRun = Boolean.TRUE.equals(req.getDryRun());
        Set<String> known = new HashSet<>();
        for (Card card : cardMapper.selectList(Wrappers.<Card>lambdaQuery()
                .eq(Card::getGroupId, group.getId())
                .select(Card::getFront))) {
            known.add(normalize(card.getFront()));
        }
        for (int i = 0; i < total; i++) {
            Req.CardSave item = req.getItems().get(i);
            if (item.getFront() == null || item.getFront().trim().isEmpty()) {
                fails.add(failRow(i + 1, "正面为空"));
                continue;
            }
            if (!known.add(normalize(item.getFront()))) {
                fails.add(failRow(i + 1, "正面内容重复"));
                continue;
            }
            if (!dryRun) {
                Card card = new Card();
                card.setGroupId(group.getId());
                card.setCardType(cardType);
                card.setFront(item.getFront().trim());
                card.setBack(item.getBack());
                card.setProjBackground(trim(item.getProjBackground()));
                card.setProjDuty(trim(item.getProjDuty()));
                card.setProjSolution(trim(item.getProjSolution()));
                card.setProjTradeoff(trim(item.getProjTradeoff()));
                card.setProjResult(trim(item.getProjResult()));
                card.setTags(trim(item.getTags()));
                card.setStatus(1);
                card.setCreatedAt(LocalDateTime.now());
                cardMapper.insert(card);
            }
            success++;
        }
        result.setTotal(total);
        result.setSuccess(success);
        result.setFail(fails.size());
        result.setFails(fails);
        log.info("cards imported group={} total={} success={} dryRun={}", group.getId(), total, success, dryRun);
        return result;
    }

    // ---------------- 用户 ----------------

    public List<Vo.UserRow> users(String kw) {
        List<User> users = userMapper.selectList(Wrappers.<User>lambdaQuery()
                .and(notBlank(kw), w -> w.like(User::getUsername, kw).or().like(User::getNickname, kw))
                .orderByAsc(User::getId));
        LocalDate bizDate = dayService.bizDate(4);
        YearMonth month = YearMonth.from(bizDate);

        List<Vo.UserRow> rows = new ArrayList<>();
        for (User user : users) {
            Vo.UserRow row = new Vo.UserRow();
            row.setUserId(user.getId());
            row.setUsername(user.getUsername());
            row.setNickname(user.getNickname());
            row.setRole(user.getRole());
            row.setCreatedAt(user.getCreatedAt() == null ? null : user.getCreatedAt().toLocalDate());
            row.setStatus(user.getStatus());
            row.setCheckinTotal(checkinService.totalFull(user.getId()));
            row.setStreak(checkinService.streak(user.getId(), bizDate));
            row.setLearnedCards(reviewMapper.selectLearnedCardIds(user.getId()).size());
            int monthCount = 0;
            for (CheckinRecord record : checkinService.recordsBetween(user.getId(), month.atDay(1), month.atEndOfMonth())) {
                if (record.getStatus() != null && record.getStatus() == CheckinService.FULL) {
                    monthCount++;
                }
            }
            row.setMonthRate((int) Math.round(monthCount * 100.0 / month.lengthOfMonth()));
            rows.add(row);
        }
        return rows;
    }

    public void setUserStatus(Long userId, Integer status) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        if ("ADMIN".equals(user.getRole())) {
            throw new BizException("管理员账号不可停用");
        }
        user.setStatus(status != null && status == 1 ? 1 : 0);
        userMapper.updateById(user);
    }

    public void deleteUser(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException(404, "用户不存在");
        }
        if ("ADMIN".equals(user.getRole())) {
            throw new BizException("管理员账号不可删除");
        }
        for (HabitItem item : habitMapper.selectList(Wrappers.<HabitItem>lambdaQuery()
                .eq(HabitItem::getUserId, userId))) {
            habitMapper.deleteById(item.getId());
        }
        checkinMapper.delete(Wrappers.<CheckinRecord>lambdaQuery().eq(CheckinRecord::getUserId, userId));
        userMapper.deleteById(userId);
    }

    public void resetUserPassword(Long userId, String password) {
        authService.resetPassword(userId, password);
    }

    // ---------------- 默认时间安排模版 ----------------

    public List<Vo.TemplateRow> templates() {
        List<Vo.TemplateRow> rows = new ArrayList<>();
        for (ScheduleTemplate template : templateMapper.selectList(Wrappers.<ScheduleTemplate>lambdaQuery()
                .orderByAsc(ScheduleTemplate::getIsDefault)
                .orderByAsc(ScheduleTemplate::getId))) {
            rows.add(toRow(template));
        }
        return rows;
    }

    public Vo.TemplateRow saveTemplate(Long id, Req.TemplateSave req) {
        if (req.getName() == null || req.getName().trim().isEmpty()) {
            throw new BizException("模版名称不能为空");
        }
        ScheduleTemplate template = id == null ? new ScheduleTemplate() : templateMapper.selectById(id);
        if (template == null) {
            throw new BizException(404, "模版不存在");
        }
        template.setName(req.getName().trim());
        template.setItems(settingService.writeItems(req.getItems()));
        template.setDailyQuestionCount(req.getDailyQuestionCount() == null ? 2 : req.getDailyQuestionCount());
        template.setDailyCardCount(req.getDailyCardCount() == null ? 10 : req.getDailyCardCount());
        template.setDailyProjectCardCount(req.getDailyProjectCardCount() == null ? 4 : req.getDailyProjectCardCount());
        template.setDailyProjectQuestionCount(
                req.getDailyProjectQuestionCount() == null ? 1 : req.getDailyProjectQuestionCount());
        template.setDayResetHour(req.getDayResetHour() == null ? 4 : req.getDayResetHour());
        if (req.getStatus() != null) {
            template.setStatus(req.getStatus() == 1 ? 1 : 0);
        }
        template.setUpdatedAt(LocalDateTime.now());
        if (id == null) {
            template.setIsDefault(0);
            template.setStatus(1);
            template.setCreatedAt(LocalDateTime.now());
            templateMapper.insert(template);
        } else {
            templateMapper.updateById(template);
        }
        return toRow(template);
    }

    public Vo.TemplateRow setDefaultTemplate(Long id) {
        ScheduleTemplate target = templateMapper.selectById(id);
        if (target == null) {
            throw new BizException(404, "模版不存在");
        }
        for (ScheduleTemplate template : templateMapper.selectList(Wrappers.<ScheduleTemplate>lambdaQuery()
                .eq(ScheduleTemplate::getIsDefault, 1))) {
            template.setIsDefault(0);
            template.setUpdatedAt(LocalDateTime.now());
            templateMapper.updateById(template);
        }
        target.setIsDefault(1);
        target.setUpdatedAt(LocalDateTime.now());
        templateMapper.updateById(target);
        return toRow(target);
    }

    public void deleteTemplate(Long id) {
        ScheduleTemplate template = templateMapper.selectById(id);
        if (template == null) {
            throw new BizException(404, "模版不存在");
        }
        if (template.getIsDefault() != null && template.getIsDefault() == 1) {
            throw new BizException("默认模版不可删除，请先指定其他模版为默认");
        }
        templateMapper.deleteById(id);
    }

    private Vo.TemplateRow toRow(ScheduleTemplate template) {
        Vo.TemplateRow row = new Vo.TemplateRow();
        row.setId(template.getId());
        row.setName(template.getName());
        row.setItems(settingService.parseItems(template.getItems()));
        row.setDailyQuestionCount(template.getDailyQuestionCount());
        row.setDailyCardCount(template.getDailyCardCount());
        row.setDailyProjectCardCount(template.getDailyProjectCardCount() == null ? 4 : template.getDailyProjectCardCount());
        row.setDailyProjectQuestionCount(
                template.getDailyProjectQuestionCount() == null ? 1 : template.getDailyProjectQuestionCount());
        row.setDayResetHour(template.getDayResetHour());
        row.setIsDefault(template.getIsDefault());
        row.setStatus(template.getStatus());
        return row;
    }

    private Map<String, Object> failRow(int row, String reason) {        Map<String, Object> map = new HashMap<>();
        map.put("row", row);
        map.put("reason", reason);
        return map;
    }

    private boolean notBlank(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private String trim(String value) {
        return value == null ? null : value.trim();
    }

    private String normalize(String title) {
        return title == null ? "" : title.trim().replaceAll("\\s+", "");
    }
}
