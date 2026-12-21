package com.zhixing.controller;

import com.zhixing.common.R;
import com.zhixing.dto.Req;
import com.zhixing.dto.Vo;
import com.zhixing.security.UserContext;
import com.zhixing.service.StudyService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/study")
@RequiredArgsConstructor
public class StudyController {

    private final StudyService studyService;

    @GetMapping("/plan")
    public R<Vo.Plan> plan() {
        return R.ok(studyService.plan(UserContext.requireUserId()));
    }

    @GetMapping("/queue")
    public R<Vo.Queue> queue(@RequestParam(required = false) String pool) {
        return R.ok(studyService.queue(UserContext.requireUserId(), pool));
    }

    @PostMapping("/card/grade")
    public R<Object> gradeCard(@RequestBody Req.GradeCard req) {
        return R.ok(studyService.gradeCard(UserContext.requireUserId(), req.getCardId(), req.getGrade(),
                Boolean.TRUE.equals(req.getSlim())));
    }

    @PostMapping("/question/grade")
    public R<Object> gradeQuestion(@RequestBody Req.GradeQuestion req) {
        return R.ok(studyService.gradeQuestion(UserContext.requireUserId(), req.getQuestionId(), req.getGrade(),
                Boolean.TRUE.equals(req.getSlim())));
    }

    @PostMapping("/answer/fix")
    public R<Void> fixAnswer(@RequestBody Req.AnswerFix req) {
        studyService.fixAnswer(UserContext.requireUserId(), req);
        return R.ok();
    }

    @GetMapping("/groups")
    public R<List<Vo.GroupRow>> groups() {
        return R.ok(studyService.groups(UserContext.requireUserId()));
    }

    @GetMapping("/categories")
    public R<List<String>> categories(@RequestParam(required = false) Integer type) {
        return R.ok(studyService.categories(type));
    }

    @GetMapping("/cards")
    public R<Vo.Page<Vo.PlanCard>> cards(@RequestParam(required = false) Long groupId,
                                         @RequestParam(required = false) String kw,
                                         @RequestParam(required = false) Integer type,
                                         @RequestParam(required = false) Integer page,
                                         @RequestParam(required = false) Integer size) {
        return R.ok(studyService.cards(UserContext.requireUserId(), groupId, kw, type, page, size));
    }

    @GetMapping("/questions")
    public R<Vo.Page<Vo.PlanQuestion>> questions(@RequestParam(required = false) String direction,
                                                 @RequestParam(required = false) String category,
                                                 @RequestParam(required = false) String kw,
                                                 @RequestParam(required = false) Integer type,
                                                 @RequestParam(required = false) Integer page,
                                                 @RequestParam(required = false) Integer size) {
        return R.ok(studyService.questions(UserContext.requireUserId(), direction, category, kw, type, page, size));
    }
}
