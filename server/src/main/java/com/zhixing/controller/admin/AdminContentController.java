package com.zhixing.controller.admin;

import com.zhixing.common.R;
import com.zhixing.dto.Req;
import com.zhixing.security.UserContext;
import com.zhixing.service.AdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理端内容大类转换：题库 / 场景题 / 知识库 / 项目卡 互转 */
@RestController
@RequestMapping("/api/admin/content")
@RequiredArgsConstructor
public class AdminContentController {

    private final AdminService adminService;

    @PostMapping("/convert")
    public R<Object> convert(@RequestBody Req.Convert req) {
        return R.ok(adminService.convert(UserContext.requireUserId(), req));
    }
}