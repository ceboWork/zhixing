package com.zhixing.controller.admin;

import com.zhixing.common.R;
import com.zhixing.dto.Req;
import com.zhixing.dto.Vo;
import com.zhixing.service.AdminService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

    private final AdminService adminService;

    @GetMapping
    public R<List<Vo.UserRow>> list(@RequestParam(required = false) String kw) {
        return R.ok(adminService.users(kw));
    }

    @PutMapping("/{id}/status")
    public R<Void> status(@PathVariable Long id, @RequestBody Req.Status req) {
        adminService.setUserStatus(id, req.getStatus());
        return R.ok();
    }

    @PutMapping("/{id}/password")
    public R<Void> resetPassword(@PathVariable Long id, @RequestBody Req.ResetPassword req) {
        adminService.resetUserPassword(id, req.getPassword());
        return R.ok();
    }

    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        adminService.deleteUser(id);
        return R.ok();
    }
}
