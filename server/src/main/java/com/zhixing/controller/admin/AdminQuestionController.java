package com.zhixing.controller.admin;

import com.zhixing.common.R;
import com.zhixing.dto.Req;
import com.zhixing.dto.Vo;
import com.zhixing.entity.InterviewQuestion;
import com.zhixing.security.UserContext;
import com.zhixing.service.AdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/questions")
@RequiredArgsConstructor
public class AdminQuestionController {

    private final AdminService adminService;

    @GetMapping
    public R<List<InterviewQuestion>> list(@RequestParam(required = false) String direction,
                                           @RequestParam(required = false) String category,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String kw,
                                           @RequestParam(required = false) Integer type) {
        return R.ok(adminService.questions(direction, category, status, kw, type));
    }

    @PostMapping
    public R<InterviewQuestion> create(@RequestBody Req.QuestionSave req) {
        return R.ok(adminService.saveQuestion(UserContext.requireUserId(), null, req));
    }

    @PutMapping("/{id}")
    public R<InterviewQuestion> update(@PathVariable Long id, @RequestBody Req.QuestionSave req) {
        return R.ok(adminService.saveQuestion(UserContext.requireUserId(), id, req));
    }

    @PutMapping("/{id}/status")
    public R<Void> status(@PathVariable Long id, @RequestBody Req.Status req) {
        adminService.setQuestionStatus(id, req.getStatus());
        return R.ok();
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        adminService.deleteQuestion(id);
        return R.ok();
    }

    @PostMapping("/import")
    public R<Vo.ImportResult> importQuestions(@RequestBody Req.QuestionImport req) {
        return R.ok(adminService.importQuestions(req));
    }
}
