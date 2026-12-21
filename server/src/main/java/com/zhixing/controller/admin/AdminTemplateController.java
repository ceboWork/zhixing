package com.zhixing.controller.admin;

import com.zhixing.common.R;
import com.zhixing.dto.Req;
import com.zhixing.dto.Vo;
import com.zhixing.service.AdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/templates")
@RequiredArgsConstructor
public class AdminTemplateController {

    private final AdminService adminService;

    @GetMapping
    public R<List<Vo.TemplateRow>> list() {
        return R.ok(adminService.templates());
    }

    @PostMapping
    public R<Vo.TemplateRow> create(@RequestBody Req.TemplateSave req) {
        return R.ok(adminService.saveTemplate(null, req));
    }

    @PutMapping("/{id}")
    public R<Vo.TemplateRow> update(@PathVariable Long id, @RequestBody Req.TemplateSave req) {
        return R.ok(adminService.saveTemplate(id, req));
    }

    @PutMapping("/{id}/default")
    public R<Vo.TemplateRow> setDefault(@PathVariable Long id) {
        return R.ok(adminService.setDefaultTemplate(id));
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        adminService.deleteTemplate(id);
        return R.ok();
    }
}
