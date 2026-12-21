package com.zhixing.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhixing.config.AppProperties;
import com.zhixing.dto.Req;
import com.zhixing.entity.Card;
import com.zhixing.entity.CardGroup;
import com.zhixing.entity.InterviewQuestion;
import com.zhixing.entity.ScheduleTemplate;
import com.zhixing.entity.User;
import com.zhixing.mapper.CardGroupMapper;
import com.zhixing.mapper.CardMapper;
import com.zhixing.mapper.InterviewQuestionMapper;
import com.zhixing.mapper.ScheduleTemplateMapper;
import com.zhixing.mapper.UserMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StreamUtils;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** 首次启动写入基础数据：默认模版、管理员、题库与卡组种子 */
@Slf4j
@Order(10)
@Component
@RequiredArgsConstructor
public class SeedService implements CommandLineRunner {

    private final AppProperties props;
    private final ObjectMapper objectMapper;
    private final UserMapper userMapper;
    private final ScheduleTemplateMapper templateMapper;
    private final InterviewQuestionMapper questionMapper;
    private final CardGroupMapper groupMapper;
    private final CardMapper cardMapper;
    private final SettingService settingService;
    private final AuthService authService;

    @Override
    public void run(String... args) {
        seedTemplate();
        User admin = seedAdmin();
        seedQuestions();
        seedCards();
        seedDemoUser();
        if (admin != null) {
            log.info("管理员账号：{}（初始密码见 ADMIN_INIT_PASSWORD 环境变量）", props.getAdmin().getUsername());
        }
    }

    private ScheduleTemplate seedTemplate() {
        List<ScheduleTemplate> exists = templateMapper.selectList(Wrappers.<ScheduleTemplate>lambdaQuery()
                .orderByAsc(ScheduleTemplate::getId));
        if (!exists.isEmpty()) {
            for (ScheduleTemplate template : exists) {
                if (template.getIsDefault() != null && template.getIsDefault() == 1) {
                    return template;
                }
            }
            return exists.get(0);
        }
        ScheduleTemplate template = new ScheduleTemplate();
        template.setName("标准工作日");
        template.setItems(settingService.writeItems(defaultItems()));
        template.setDailyQuestionCount(2);
        template.setDailyCardCount(10);
        template.setDailyProjectCardCount(4);
        template.setDailyProjectQuestionCount(1);
        template.setDayResetHour(4);
        template.setIsDefault(1);
        template.setStatus(1);
        template.setCreatedAt(LocalDateTime.now());
        template.setUpdatedAt(LocalDateTime.now());
        templateMapper.insert(template);
        log.info("seeded default schedule template: {}", template.getName());
        return template;
    }

    private List<Req.TemplateItem> defaultItems() {
        List<Req.TemplateItem> items = new ArrayList<>();
        items.add(item("起床", "⏰", "07:00", 1));
        items.add(item("洗脸刷牙", "🪥", "07:20", 1));
        items.add(item("运动 30 分钟", "🏃", "20:00", 1));
        items.add(item("学习打卡", "📚", "21:30", 0));
        items.add(item("睡前复盘", "📝", "22:40", 0));
        return items;
    }

    private Req.TemplateItem item(String name, String icon, String time, Integer required) {
        Req.TemplateItem item = new Req.TemplateItem();
        item.setName(name);
        item.setIcon(icon);
        item.setTime(time);
        item.setRequired(required);
        return item;
    }

    private User seedAdmin() {
        String username = props.getAdmin().getUsername();
        User admin = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getUsername, username));
        if (admin != null) {
            return admin;
        }
        String initPassword = props.getAdmin().getInitPassword();
        if (initPassword == null || initPassword.trim().isEmpty()) {
            log.warn("未配置 zhixing.admin.init-password，跳过管理员初始化");
            return null;
        }
        admin = new User();
        admin.setUsername(username);
        admin.setPasswordHash(authService.encode(initPassword));
        admin.setNickname(props.getAdmin().getNickname());
        admin.setRole("ADMIN");
        admin.setStatus(1);
        admin.setCreatedAt(LocalDateTime.now());
        userMapper.insert(admin);
        log.info("seeded admin user: {}", username);
        return admin;
    }

    private void seedDemoUser() {
        if (!props.getSeed().isDemoUser()) {
            return;
        }
        User demo = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getUsername, "demo"));
        if (demo != null) {
            return;
        }
        Req.Register req = new Req.Register();
        req.setUsername("demo");
        req.setPassword("demo123456");
        req.setNickname("演示账号");
        authService.register(req);
        log.info("seeded demo user: demo / demo123456");
    }

    private void seedQuestions() {
        if (questionMapper.selectCount(null) > 0) {
            return;
        }
        try {
            List<Req.QuestionSave> list = read("seed/questions.json",
                    new TypeReference<List<Req.QuestionSave>>() {
                    });
            int count = 0;
            for (Req.QuestionSave save : list) {
                if (save.getTitle() == null || save.getTitle().trim().isEmpty()) {
                    continue;
                }
                InterviewQuestion question = new InterviewQuestion();
                question.setDirection(save.getDirection() == null ? "Java" : save.getDirection());
                question.setCategory(save.getCategory());
                question.setSubCategory(save.getSubCategory());
                question.setTitle(save.getTitle().trim());
                question.setAnswer(save.getAnswer());
                question.setDifficulty(save.getDifficulty() == null ? "基础" : save.getDifficulty());
                question.setStatus(1);
                question.setCreatedAt(LocalDateTime.now());
                question.setUpdatedAt(LocalDateTime.now());
                questionMapper.insert(question);
                count++;
            }
            log.info("seeded interview questions: {}", count);
        } catch (Exception e) {
            log.error("seed questions failed: {}", e.getMessage());
        }
    }

    private void seedCards() {
        if (cardMapper.selectCount(null) > 0) {
            return;
        }
        try {
            List<SeedGroup> groups = read("seed/cards.json", new TypeReference<List<SeedGroup>>() {
            });
            int cardCount = 0;
            for (SeedGroup seed : groups) {
                CardGroup group = new CardGroup();
                group.setUserId(null);
                group.setDirection(seed.getDirection());
                group.setName(seed.getName());
                group.setDescription(seed.getDescription());
                group.setStatus(1);
                group.setCreatedAt(LocalDateTime.now());
                groupMapper.insert(group);
                if (seed.getCards() == null) {
                    continue;
                }
                for (SeedCard seedCard : seed.getCards()) {
                    if (seedCard.getFront() == null || seedCard.getFront().trim().isEmpty()) {
                        continue;
                    }
                    Card card = new Card();
                    card.setGroupId(group.getId());
                    card.setUserId(null);
                    card.setFront(seedCard.getFront().trim());
                    card.setBack(seedCard.getBack());
                    card.setTags(seedCard.getTags());
                    card.setStatus(1);
                    card.setCreatedAt(LocalDateTime.now());
                    cardMapper.insert(card);
                    cardCount++;
                }
            }
            log.info("seeded card groups={} cards={}", groups.size(), cardCount);
        } catch (Exception e) {
            log.error("seed cards failed: {}", e.getMessage());
        }
    }

    private <T> T read(String path, TypeReference<T> type) throws Exception {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            String json = StreamUtils.copyToString(in, StandardCharsets.UTF_8);
            return objectMapper.readValue(json, type);
        }
    }

    @Data
    public static class SeedGroup {
        private String direction;
        private String name;
        private String description;
        private List<SeedCard> cards = Arrays.asList();
    }

    @Data
    public static class SeedCard {
        private String front;
        private String back;
        private String tags;
    }
}
